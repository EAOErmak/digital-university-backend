package kz.digitaluniversity.lab;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PartitionDemoTest {
    @Test void independentSha256PrefixRoutingVectors() {
        // Expected values independently computed with Python hashlib (big-endian first 4 bytes).
        assertEquals(1,PartitionDemo.shard(1)); assertEquals(0,PartitionDemo.shard(2));
        assertEquals(1,PartitionDemo.shard(3)); assertEquals(0,PartitionDemo.shard(12345));
    }
    @Test void invalidIdentityRejected() { assertThrows(IllegalArgumentException.class,()->PartitionDemo.shard(0)); }
    @Test void deterministicAcrossCalls() { assertEquals(PartitionDemo.shard(12345),PartitionDemo.shard(12345)); }
    @Test void bothNodesUsedWithoutSevereUniformIdSkew() {
        int a=0; for(int i=1;i<=1000;i++) if(PartitionDemo.shard(i)==0) a++;
        assertTrue(a>400 && a<600,"Uniform IDs should exercise both physical nodes");
    }
    @Test void jsonEscapesText() { assertEquals("\"a\\\"b\\n\"",PartitionDemo.json("a\"b\n")); }
}
