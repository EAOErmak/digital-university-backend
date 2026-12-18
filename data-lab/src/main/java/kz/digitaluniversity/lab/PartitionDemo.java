package kz.digitaluniversity.lab;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

/** Operator-only CLI over a derived enrollment snapshot, never an application repository. */
public final class PartitionDemo {
    private static final int NODES = 2; // Fixed layout, NOT consistent hashing or automatic rebalancing.
    static int shard(long enrollmentId) {
        if (enrollmentId <= 0) throw new IllegalArgumentException("Positive enrollment ID required");
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Long.toString(enrollmentId).getBytes(StandardCharsets.UTF_8));
            long prefix = ((hash[0] & 255L) << 24) | ((hash[1] & 255L) << 16) | ((hash[2] & 255L) << 8) | (hash[3] & 255L);
            return (int)(prefix % NODES);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static String env(String name, String fallback) { return System.getenv().getOrDefault(name, fallback); }
    private static Connection connect(int node) throws SQLException {
        return DriverManager.getConnection(env("SHARD_" + node + "_URL", "jdbc:postgresql://shard-" + node + "-db:5432/partition_lab?connectTimeout=5&socketTimeout=15"),
                env("SHARD_USER", "lab"), env("SHARD_PASSWORD", "partition_demo"));
    }
    private static void schema(Connection c, int node) throws SQLException {
        try (var s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS enrollment_read_model (enrollment_id BIGINT PRIMARY KEY CHECK(enrollment_id>0),"
                    + "user_id BIGINT NOT NULL CHECK(user_id>0), course_id BIGINT NOT NULL CHECK(course_id>0),"
                    + "status VARCHAR(20) NOT NULL CHECK(status IN ('ENROLLED','STUDYING','COMPLETED','FAILED')),"
                    + "shard_id INT NOT NULL CHECK(shard_id=" + node + "))");
            s.execute("CREATE INDEX IF NOT EXISTS read_model_course ON enrollment_read_model(course_id,status)");
        }
    }
    private static Map<String,Object> importSnapshot(Path path) throws Exception {
        try (Connection a = connect(0); Connection b = connect(1); BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            schema(a,0); schema(b,1);
            a.setAutoCommit(false); b.setAutoCommit(false);
            String insert = "INSERT INTO enrollment_read_model VALUES (?,?,?,?,?) ON CONFLICT(enrollment_id) DO UPDATE SET user_id=excluded.user_id,course_id=excluded.course_id,status=excluded.status";
            try (var pa = a.prepareStatement(insert); var pb = b.prepareStatement(insert)) {
                if (!"enrollment_id,user_id,course_id,status".equals(reader.readLine())) throw new IllegalArgumentException("Expected numeric enrollment snapshot CSV header");
                long[] counts = {0,0};
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) continue;
                    String[] fields = line.split(",",-1);
                    if (fields.length != 4) throw new IllegalArgumentException("Four CSV fields required");
                    long id = Long.parseLong(fields[0]), user = Long.parseLong(fields[1]), course = Long.parseLong(fields[2]);
                    if (user <= 0 || course <= 0 || !Set.of("ENROLLED","STUDYING","COMPLETED","FAILED").contains(fields[3])) throw new IllegalArgumentException("Invalid snapshot identity/status");
                    int node = shard(id); var ps = node == 0 ? pa : pb;
                    ps.setLong(1,id); ps.setLong(2,user); ps.setLong(3,course); ps.setString(4,fields[3]); ps.setInt(5,node); ps.addBatch();
                    counts[node]++;
                    if ((counts[0] + counts[1]) % 1000 == 0) { pa.executeBatch(); pb.executeBatch(); }
                }
                pa.executeBatch(); pb.executeBatch();
                // Two LOCAL commits. A failure of the second is not a distributed rollback.
                a.commit(); b.commit();
                return Map.of("operation","import", "snapshotRows",counts[0]+counts[1],"routedRows",List.of(counts[0],counts[1]),"layout","sha256-prefix32 mod 2");
            } catch (Exception error) { a.rollback(); b.rollback(); throw error; }
        }
    }
    private static Map<String,Object> find(long id) throws SQLException {
        int node = shard(id);
        try (var c = connect(node); var ps = c.prepareStatement("SELECT enrollment_id,user_id,course_id,status FROM enrollment_read_model WHERE enrollment_id=?")) {
            ps.setLong(1,id);
            try(var rs=ps.executeQuery()) {
                Map<String,Object> result=new LinkedHashMap<>();
                result.put("operation","addressed-find"); result.put("node",node); result.put("nodesContacted",1);
                result.put("found",rs.next());
                if(Boolean.TRUE.equals(result.get("found"))) {result.put("enrollmentId",rs.getLong(1));result.put("userId",rs.getLong(2));result.put("courseId",rs.getLong(3));result.put("status",rs.getString(4));}
                return result;
            }
        }
    }
    private static Map<String,Long> localCounts(int node) throws SQLException {
        try(var c=connect(node);var s=c.createStatement();var rs=s.executeQuery("SELECT course_id,status,count(*) FROM enrollment_read_model GROUP BY course_id,status ORDER BY course_id,status")) {
            Map<String,Long> groups=new TreeMap<>();
            while(rs.next()) groups.put(rs.getLong(1)+":"+rs.getString(2),rs.getLong(3));
            return groups;
        }
    }
    private static Map<String,Object> scatter() throws Exception {
        try(var pool=Executors.newFixedThreadPool(NODES)) {
            List<Future<Map<String,Long>>> jobs=new ArrayList<>();
            for(int i=0;i<NODES;i++) {final int node=i;jobs.add(pool.submit(()->localCounts(node)));}
            Map<String,Long> merged=new TreeMap<>();
            for(var job:jobs) job.get(30,TimeUnit.SECONDS).forEach((key,value)->merged.merge(key,value,Long::sum));
            return Map.of("operation","scatter-gather", "nodesContacted",NODES,"groups",merged,"total",merged.values().stream().mapToLong(Long::longValue).sum());
        }
    }
    private static Map<String,Object> verify() throws SQLException {
        Set<Long> seen=new HashSet<>(); List<Long> counts=new ArrayList<>();
        for(int node=0;node<NODES;node++) {
            long count=0;
            try(var c=connect(node);var s=c.createStatement();var rs=s.executeQuery("SELECT enrollment_id,shard_id FROM enrollment_read_model")) {
                while(rs.next()) {
                    long id=rs.getLong(1);
                    if(shard(id)!=node || rs.getInt(2)!=node || !seen.add(id)) throw new IllegalStateException("Misrouted or duplicate enrollment: "+id);
                    count++;
                }
            }
            counts.add(count);
        }
        return Map.of("operation","verify", "total",seen.size(),"nodeCounts",counts,"correctRouting",true);
    }
    // Only our own bounded strings/numbers/maps are encoded; no new JSON dependency.
    static String json(Object value) {
        if(value instanceof Map<?,?> map) return "{"+String.join(",",map.entrySet().stream().map(e->json(e.getKey().toString())+":"+json(e.getValue())).toList())+"}";
        if(value instanceof Collection<?> list) return "["+String.join(",",list.stream().map(PartitionDemo::json).toList())+"]";
        if(value instanceof Number || value instanceof Boolean) return value.toString();
        return "\""+value.toString().replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r").replace("\t","\\t")+"\"";
    }
    public static void main(String[] args) throws Exception {
        if(args.length==0) throw new IllegalArgumentException("Commands: import /data/enrollments.csv | find ID | scatter | verify | route ID");
        Object result=switch(args[0]) {
            case "import" -> importSnapshot(Path.of(args[1]));
            case "find" -> find(Long.parseLong(args[1]));
            case "scatter" -> scatter();
            case "verify" -> verify();
            case "route" -> Map.of("enrollmentId",Long.parseLong(args[1]),"node",shard(Long.parseLong(args[1])));
            default -> throw new IllegalArgumentException("Unknown command");
        };
        System.out.println(json(result));
    }
}
