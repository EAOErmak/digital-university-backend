"""Real, isolated PostgreSQL/Kafka/HTTP teaching experiments. Python 3 standard library.

Run from this checkout: python scripts/data_intensive.py <stage>.
Never removes volumes or touches native Windows PostgreSQL. Each fault has finally
recovery. This is an operator, not an application service or cross-service repository.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import statistics
import subprocess
import time
import urllib.request
import urllib.error
import uuid

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs/data-intensive/evidence'
OUT.mkdir(parents=True, exist_ok=True)
DC = ['docker', 'compose']
LAB = DC + ['-f', 'compose.yaml', '-f', 'compose.labs.yaml', '--profile', 'labs']
RUN = {'startedUtc': datetime.now(timezone.utc).isoformat(), 'commands': [], 'checks': []}


def command(args, data=None, check=True, timeout=120):
    start = time.perf_counter()
    p = subprocess.run(args, input=data, text=True, encoding='utf-8', errors='replace', capture_output=True, cwd=ROOT, timeout=timeout)
    RUN['commands'].append({'args': args, 'exitCode': p.returncode, 'seconds': round(time.perf_counter()-start, 4), 'stdout': p.stdout, 'stderr': p.stderr})
    if check and p.returncode:
        raise RuntimeError(f'Command failed ({p.returncode}): {args}: {p.stderr[-1500:]}')
    return p


def sql(service, text, check=True, labs=False):
    db = 'academic' if service == 'academic-standby' else 'partition_lab' if service.startswith('shard-') else service
    user = 'lab' if db == 'partition_lab' else db
    container = service if service == 'academic-standby' or service.startswith('shard-') else service+'-db'
    return command((LAB if labs else DC) + ['exec', '-T', container, 'psql', '-X', '-v', 'ON_ERROR_STOP=1', '-U', user, '-d', db, '-At', '-c', text], check=check).stdout.strip()


def scalar(service, text): return int(sql(service, text))


def wait(predicate, seconds=120, description='condition'):
    deadline = time.monotonic()+seconds
    last = None
    while time.monotonic() < deadline:
        try:
            value = predicate()
            if value: return value
        except Exception as error: last = str(error)
        time.sleep(.4)
    raise AssertionError(f'Timeout waiting for {description}; last error: {last}')


def passed(name, **data):
    RUN['checks'].append({'name': name, 'status': 'PASS', **data})
    print('PASS:', name, flush=True)


def api(service, path, method='GET', body=None, token=None, log=True):
    headers={'Content-Type':'application/json'}
    if token: headers['Authorization']='Bearer '+token
    request = urllib.request.Request(f'http://127.0.0.1:{PORTS[service]}{path}', headers=headers,
        data=None if body is None else json.dumps(body).encode('utf-8'), method=method)
    start=time.perf_counter()
    try:
        with urllib.request.urlopen(request,timeout=30) as response: code, raw=response.status,response.read()
    except urllib.error.HTTPError as error: code,raw=error.code,error.read()
    duration=time.perf_counter()-start
    value=json.loads(raw) if raw else None
    if log: RUN['commands'].append({'http':method, 'service':service,'path':path,'status':code,'seconds':round(duration,6)})
    return code,value,duration,len(raw)


def fixture(student_count=1):
    suffix=uuid.uuid4().hex
    password='DataIntensiveDemo123!'
    email=f'di-teacher-{suffix}@example.test'
    code,teacher,*_=api('academic','/auth/register','POST',{'name':'DI Teacher','email':email,'password':password})
    assert code==201,code
    sql('academic',f"UPDATE users SET user_type='TEACHER' WHERE id={teacher['userId']}")
    code,login,*_=api('academic','/auth/login','POST',{'email':email,'password':password})
    assert code==200
    token=login['accessToken']
    students=[]
    for i in range(student_count):
        code,student,*_=api('academic','/auth/register','POST',{'name':'DI Student','email':f'di-student-{i}-{suffix}@example.test','password':password})
        assert code==201,code
        students.append(student['userId'])
    code,course,*_=api('academic','/course','POST',{'name':'Data Intensive Demo','description':suffix},token)
    assert code==200
    result={'students':students,'course':course['id'],'teacher':teacher['userId'],'token':token}
    RUN['fixture']={k:v for k,v in result.items() if k!='token'}
    return result


def enroll(f):
    code,row,*_=api('academic','/enrollment','POST',{'user_id':f['students'][0],'course_id':f['course']},f['token'])
    assert code==200,(code,row)
    return row['id']


def transition(f, enrollment, status):
    code,row,*_=api('academic',f'/enrollment/{enrollment}/status?status={status}','PATCH',token=f['token'])
    assert code==200,(code,row)


def projection(enrollment, status):
    return sql('learning',f'SELECT status FROM learning_plans WHERE enrollment_id={enrollment}')==status and sql('certificate',f'SELECT status FROM enrollment_registry WHERE enrollment_id={enrollment}')==status


def completion_payload(enrollment):
    return json.loads(wait(lambda: sql('learning',f"SELECT payload FROM outbox WHERE event_key='{enrollment}' AND published_at IS NOT NULL ORDER BY sequence_id DESC LIMIT 1"),description='published learning completion'))


def publish(topic,payload,key=None):
    args=DC+['exec','-T','kafka','/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','kafka:29092','--topic',topic]
    raw=payload if isinstance(payload,str) else json.dumps(payload,ensure_ascii=False)
    if key is not None:
        args+=['--property','parse.key=true','--property','key.separator=:']
        raw=f'{key}:{raw}'
    command(args,raw+'\n')


def healthy():
    for service in PORTS:
        wait(lambda: api(service,'/actuator/health/readiness',log=False)[0]==200,seconds=180,description=service+' readiness')
    text=command(DC+['ps','--format','json']).stdout
    passed('Four services ready with Kafka consumer assignments and own databases', containers=text)


def inventory():
    for service in PORTS:
        queries={
          'identity':"SELECT current_database(),current_user,current_setting('transaction_isolation'),version()",
          'columns':"SELECT table_name,column_name,data_type,is_nullable FROM information_schema.columns WHERE table_schema='public' ORDER BY table_name,ordinal_position",
          'constraints':"SELECT conrelid::regclass,conname,pg_get_constraintdef(oid) FROM pg_constraint WHERE connamespace='public'::regnamespace ORDER BY conrelid::regclass::text,conname",
          'indexes':"SELECT tablename,indexname,indexdef FROM pg_indexes WHERE schemaname='public' ORDER BY tablename,indexname"}
        passed(service+' schema inventory', **{name:sql(service,q) for name,q in queries.items()})
    command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-topics.sh','--bootstrap-server','kafka:29092','--describe'])
    quorum=command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-metadata-quorum.sh','--bootstrap-server','kafka:29092','describe','--status']).stdout
    passed('Kafka KRaft inspected; single controller is not a failover quorum demonstration', quorum=quorum)


def queries():
    sql('academic',(ROOT/'labs/sql/index_experiment.sql').read_text())
    query='SELECT * FROM di_lab.enrollment_search WHERE user_id=42 ORDER BY id'
    def plan(): return json.loads(sql('academic','EXPLAIN (ANALYZE,BUFFERS,FORMAT JSON) '+query))[0]
    before=plan()
    sql('academic','CREATE INDEX enrollment_search_user_history ON di_lab.enrollment_search(user_id,id); ANALYZE di_lab.enrollment_search')
    after=plan()
    assert before['Plan']['Actual Rows']==after['Plan']['Actual Rows']==10
    assert 'enrollment_search_user_history' in json.dumps(after)
    passed('Same selective query before/after B-tree without forced planner settings',rows=100000,before=before,after=after,
        tableBytes=scalar('academic',"SELECT pg_relation_size('di_lab.enrollment_search')"),
        indexBytes=scalar('academic',"SELECT pg_relation_size('di_lab.enrollment_search_user_history')"))
    broad=json.loads(sql('academic','EXPLAIN (ANALYZE,BUFFERS,FORMAT JSON) SELECT * FROM di_lab.enrollment_search WHERE user_id>0'))[0]
    passed('Broad predicate leaves access-path choice to planner',plan=broad)
    results=sql('academic',(ROOT/'labs/sql/business_queries.sql').read_text())
    passed('Real business filtering, joins and course completion aggregation',sqlResults=results)


def transactions():
    f=fixture()
    student=f['students'][0]
    before=scalar('academic',f'SELECT count(*) FROM enrollments WHERE user_id={student}')
    trigger=f"""CREATE OR REPLACE FUNCTION di_fail_outbox() RETURNS trigger LANGUAGE plpgsql AS $$
    BEGIN IF (NEW.payload::jsonb->>'userId')::bigint={student} THEN RAISE EXCEPTION 'DI deliberate outbox failure'; END IF; RETURN NEW; END $$;
    CREATE TRIGGER di_fail_outbox BEFORE INSERT ON outbox FOR EACH ROW EXECUTE FUNCTION di_fail_outbox();"""
    try:
        sql('academic',trigger)
        code,_,*_=api('academic','/enrollment','POST',{'user_id':student,'course_id':f['course']},f['token'])
        assert code==500,code
        assert scalar('academic',f'SELECT count(*) FROM enrollments WHERE user_id={student}')==before
        assert scalar('academic',f"SELECT count(*) FROM outbox WHERE (payload::jsonb->>'userId')::bigint={student}")==0
        passed('Real API transaction rolls back enrollment when outbox insert fails',httpStatus=code,student=student)
    finally: sql('academic','DROP TRIGGER IF EXISTS di_fail_outbox ON outbox; DROP FUNCTION IF EXISTS di_fail_outbox()')
    enrollment=enroll(f)
    wait(lambda:projection(enrollment,'ENROLLED'))
    # A consumer's receipt must disappear when its business insert fails.
    try:
        sql('certificate',f"""CREATE SCHEMA IF NOT EXISTS di_lab;
        CREATE SEQUENCE IF NOT EXISTS di_lab.certificate_failure_attempts;
        ALTER SEQUENCE di_lab.certificate_failure_attempts RESTART WITH 1;
        CREATE OR REPLACE FUNCTION di_fail_certificate() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN IF NEW.enrollment_id={enrollment} THEN PERFORM nextval('di_lab.certificate_failure_attempts'); RAISE EXCEPTION 'DI deliberate business insert failure'; END IF; RETURN NEW; END $$;
        CREATE TRIGGER di_fail_certificate BEFORE INSERT ON certificates FOR EACH ROW EXECUTE FUNCTION di_fail_certificate();""")
        transition(f,enrollment,'STUDYING');wait(lambda:projection(enrollment,'STUDYING'))
        transition(f,enrollment,'COMPLETED');wait(lambda:projection(enrollment,'COMPLETED'))
        payload=completion_payload(enrollment)
        # Wait until its shared DLT actually contains this event before removing the fault.
        def in_dlt():
            p=command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-console-consumer.sh','--bootstrap-server','kafka:29092','--topic','university.learning.v1.DLT','--from-beginning','--timeout-ms','2000','--property','print.headers=true'],check=False,timeout=20)
            return payload['eventId'] in p.stdout and p.stdout
        evidence=wait(in_dlt,description='failed business effect DLT')
        assert scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==0
        assert scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==0
        attempts=scalar('certificate','SELECT last_value FROM di_lab.certificate_failure_attempts')
        assert attempts==4,attempts
        passed('Consumer effect failure rolls back inbox; initial attempt plus three retries exhaust into DLT',enrollment=enrollment,eventId=payload['eventId'],observedAttempts=attempts,dlt=evidence)
    finally: sql('certificate','DROP TRIGGER IF EXISTS di_fail_certificate ON certificates; DROP FUNCTION IF EXISTS di_fail_certificate()')
    publish('university.learning.v1',payload,enrollment)
    wait(lambda:scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==1)
    assert scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==1
    passed('Controlled same-ID DLT recovery applies business effect and inbox together',enrollment=enrollment)
    # Competing claims on one canonical email, enforced by the real unique index.
    email=f'di-unique-{uuid.uuid4().hex}@example.test'
    def register(_): return api('academic','/auth/register','POST',{'name':'Concurrent','email':email,'password':'ConcurrencyDemo123!'})[0]
    with ThreadPoolExecutor(2) as pool: codes=list(pool.map(register,range(2)))
    assert sorted(codes)==[201,409],codes
    assert scalar('academic',f"SELECT count(*) FROM users WHERE lower(email)='{email}'")==1
    passed('Concurrent uniqueness is a single-owner claim, not global consensus',httpStatuses=codes)
    # Real PostgreSQL deadlock over two isolated probe rows, not application data.
    sql('academic','CREATE SCHEMA IF NOT EXISTS di_lab; CREATE TABLE IF NOT EXISTS di_lab.deadlock_probe(id INT PRIMARY KEY,value INT NOT NULL); INSERT INTO di_lab.deadlock_probe VALUES(1,0),(2,0) ON CONFLICT(id) DO UPDATE SET value=0')
    def deadlock(first,second,pause=True):
        statement=f"SET deadlock_timeout='300ms'; BEGIN; UPDATE di_lab.deadlock_probe SET value=value+1 WHERE id={first};"+('SELECT pg_sleep(1);' if pause else '')+f'UPDATE di_lab.deadlock_probe SET value=value+1 WHERE id={second}; COMMIT;'
        return command(DC+['exec','-T','academic-db','psql','-X','-v','ON_ERROR_STOP=1','-v','VERBOSITY=verbose','-U','academic','-d','academic','-c',statement],check=False)
    with ThreadPoolExecutor(2) as pool: replies=list(pool.map(lambda pair:deadlock(*pair),[(1,2),(2,1)]))
    assert sorted(p.returncode for p in replies)==[0,1] or sorted(p.returncode for p in replies)==[0,3]
    loser=next(i for i,p in enumerate(replies) if p.returncode)
    assert '40P01' in replies[loser].stderr
    retry=deadlock(*[(1,2),(2,1)][loser],pause=False)
    assert retry.returncode==0
    assert sql('academic','SELECT string_agg(value::text,\',\' ORDER BY id) FROM di_lab.deadlock_probe')=='2,2'
    passed('Real deadlock rolls back one participant; one bounded operator retry succeeds',sqlstate='40P01',values=[2,2])
    # The owning API must report a storage outage, not a misleading authorization error.
    try:
        command(DC+['stop','academic-db'])
        code,body,*_=api('academic','/enrollment','POST',{'user_id':student,'course_id':f['course']},f['token'])
        assert code==503,(code,body)
        passed('Producer database outage returns a controlled 503',httpStatus=code,body=body)
    finally: command(DC+['start','academic-db'])
    wait(lambda:api('academic','/actuator/health/readiness',log=False)[0]==200,description='Academic DB recovery')


def evolution():
    f=fixture();enrollment=enroll(f);wait(lambda:projection(enrollment,'ENROLLED'))
    transition(f,enrollment,'STUDYING');wait(lambda:projection(enrollment,'STUDYING'))
    transition(f,enrollment,'COMPLETED');wait(lambda:projection(enrollment,'COMPLETED'))
    payload=completion_payload(enrollment)
    wait(lambda:scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==1)
    payload['eventId']=str(uuid.uuid4());payload['correlationId']='защита-'+uuid.uuid4().hex
    payload['futureMetadata']={'source':'teaching-lab'}
    publish('university.learning.v1',payload,enrollment)
    for service in ['certificate','notification']:
        wait(lambda service=service:scalar(service,f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==1)
    assert scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==1
    passed('Additive metadata and UTF-8 traverse real Kafka; required identity and certificate uniqueness retained',payload=payload)


def conflict():
    f=fixture();enrollment=enroll(f);wait(lambda:projection(enrollment,'ENROLLED'))
    transition(f,enrollment,'STUDYING');wait(lambda:projection(enrollment,'STUDYING'))
    statement=f'BEGIN; SELECT id FROM enrollments WHERE id={enrollment} FOR UPDATE; SELECT pg_sleep(8) /* DI_RACE_LOCK */; ROLLBACK;'
    lock=subprocess.Popen(DC+['exec','-T','academic-db','psql','-U','academic','-d','academic','-c',statement],cwd=ROOT,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True)
    try:
        wait(lambda:scalar('academic',"SELECT count(*) FROM pg_stat_activity WHERE query LIKE '%DI_RACE_LOCK%' AND wait_event='PgSleep'")>0)
        def request(status):
            code,body,*_=api('academic',f'/enrollment/{enrollment}/status?status={status}','PATCH',token=f['token'])
            return {'requested':status,'http':code,'body':body}
        with ThreadPoolExecutor(2) as pool: replies=list(pool.map(request,['COMPLETED','FAILED']))
        assert sorted(r['http'] for r in replies)==[200,409]
    finally:
        sql('academic',"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE query LIKE '%DI_RACE_LOCK%' AND wait_event='PgSleep' AND pid<>pg_backend_pid()",check=False)
        lock.communicate(timeout=12)
    status=sql('academic',f'SELECT status FROM enrollments WHERE id={enrollment}')
    wait(lambda:projection(enrollment,status))
    expected=int(status=='COMPLETED')
    wait(lambda:scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==expected)
    assert scalar('academic',f"SELECT count(*) FROM outbox WHERE event_key='{enrollment}'")==3
    passed('Concurrent conflicting HTTP requests: one 200, one 409 and matching business stores',enrollment=enrollment,replies=replies,academicStatus=status,learningStatus=status,certificateRegistryStatus=status,certificates=expected)


def invalid():
    f=fixture();enrollment=enroll(f);wait(lambda:projection(enrollment,'ENROLLED'))
    transition(f,enrollment,'STUDYING');wait(lambda:projection(enrollment,'STUDYING'))
    payload={'eventId':str(uuid.uuid4()),'schemaVersion':1,'eventType':'LearningCompleted','occurredAt':datetime.now(timezone.utc).isoformat(),
        'enrollmentId':enrollment,'userId':f['students'][0]+100000,'courseId':f['course'],'status':'COMPLETED'}
    publish('university.learning.v1',payload,enrollment)
    def rejected():
        p=command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-console-consumer.sh','--bootstrap-server','kafka:29092','--topic','university.learning.v1.DLT','--from-beginning','--timeout-ms','1500','--property','print.headers=true'],check=False,timeout=20)
        return p.stdout if payload['eventId'] in p.stdout else None
    dlt=wait(rejected,description='identity mismatch in DLT')
    assert scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==0
    assert scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==0
    passed('Wrong identity is dead-lettered and cannot issue a certificate',enrollment=enrollment,eventId=payload['eventId'],dlt=dlt)


def load(requests):
    if requests<20 or requests>5000: raise ValueError('Use 20..5000 local requests per concurrency level')
    f=fixture(20)
    for _ in range(15): assert api('academic',f"/enrollment/user/{f['students'][0]}",token=f['token'],log=False)[0]==200
    command(['docker','info','--format','{{.NCPU}} CPUs | {{.MemTotal}} bytes | Docker {{.ServerVersion}}'])
    sample_stats=command(['docker','stats','--no-stream','--format','{{json .}}']).stdout
    batches=[]
    for concurrency in [1,8]:
        began=datetime.now(timezone.utc).isoformat()
        def one(i):
            student=f['students'][(i//5)%len(f['students'])]
            write=i%5==0
            try:
                code,obj,seconds,size=api('academic','/enrollment' if write else f'/enrollment/user/{student}',
                    'POST' if write else 'GET',{'user_id':student,'course_id':f['course']} if write else None,f['token'],log=False)
                return {'i':i,'kind':'write' if write else 'read','status':code,'ms':round(seconds*1000,4),'responseBytes':size,'enrollment':obj.get('id') if write and isinstance(obj,dict) else None}
            except Exception as error: return {'i':i,'kind':'write' if write else 'read','status':0,'error':str(error),'ms':30000,'responseBytes':0,'enrollment':None}
        start=time.perf_counter()
        with ThreadPoolExecutor(concurrency) as pool: samples=list(pool.map(one,range(requests)))
        duration=time.perf_counter()-start
        ids=[s['enrollment'] for s in samples if s['enrollment']]
        errors=[s for s in samples if s['status']!=200]
        pending=scalar('academic','SELECT count(*) FROM outbox WHERE published_at IS NULL')
        drain_start=time.perf_counter()
        id_list=','.join(map(str,ids)) or '0'
        wait(lambda:scalar('learning',f'SELECT count(*) FROM learning_plans WHERE enrollment_id IN ({id_list})')==len(ids),description='all load writes reach Learning')
        drain=time.perf_counter()-drain_start
        ms=sorted(s['ms'] for s in samples)
        def percentile(p): return ms[max(0,min(len(ms)-1,__import__('math').ceil(p*len(ms))-1))]
        keys=','.join("'"+str(i)+"'" for i in ids) or "'0'"
        creations=scalar('academic',f"SELECT count(*) FROM outbox WHERE event_key IN ({keys}) AND payload::jsonb->>'eventType'='EnrollmentCreated'")
        assert creations==len(ids)
        result={'startedUtc':began,'requests':requests,'concurrency':concurrency,'seconds':round(duration,4),'throughputRps':round(requests/duration,3),
            'p50Ms':percentile(.50),'p95Ms':percentile(.95),'p99Ms':percentile(.99),'errors':len(errors),'writes':len(ids),'readWriteRatio':'80:20',
            'students':len(f['students']),'readRequests':sum(s['kind']=='read' for s in samples),'writeRequests':sum(s['kind']=='write' for s in samples),
            'responseBytes':sum(s['responseBytes'] for s in samples),'pendingOutboxAfterHttp':pending,'postHttpDrainSeconds':round(drain,3),
            'acceptedBusinessEvents':creations,'acceptedEventsPerSecond':round(creations/duration,3),
            'learningRowsVerified':len(ids),'samples':samples}
        batches.append(result)
        assert not errors, errors[:3]
    passed('Reproducible mixed local HTTP load; eventual database effects verified',batches=batches,containerStatsBefore=sample_stats,
        totalEnrollments=scalar('academic','SELECT count(*) FROM enrollments'),databaseBytes=scalar('academic',"SELECT pg_database_size('academic')"))


def labs_start():
    command(LAB+['up','-d','--wait','academic-db'],timeout=180)
    command(LAB+['exec','-T','academic-db','sh','/labs/setup-primary.sh'])
    command(LAB+['up','-d','--wait','academic-standby','shard-0-db','shard-1-db'],timeout=180)
    command(LAB+['build','data-lab'],timeout=900)
    passed('Optional physical standby and two partition nodes start in isolated profile')


def replication():
    assert sql('academic-standby','SELECT pg_is_in_recovery()',labs=True)=='t'
    assert sql('academic',"SHOW synchronous_standby_names")==''
    sql('academic','CREATE SCHEMA IF NOT EXISTS di_lab; CREATE TABLE IF NOT EXISTS di_lab.replication_probe(id TEXT PRIMARY KEY,value TEXT NOT NULL)')
    probe=uuid.uuid4().hex
    sql('academic',f"INSERT INTO di_lab.replication_probe VALUES('{probe}','before')")
    wait(lambda:sql('academic-standby',f"SELECT value FROM di_lab.replication_probe WHERE id='{probe}'",labs=True)=='before')
    p=command(LAB+['exec','-T','academic-standby','psql','-v','ON_ERROR_STOP=1','-U','academic','-d','academic','-c',f"UPDATE di_lab.replication_probe SET value='forbidden' WHERE id='{probe}'"],check=False)
    assert p.returncode!=0 and 'read-only' in p.stderr
    try:
        sql('academic-standby','SELECT pg_wal_replay_pause()',labs=True)
        wait(lambda:sql('academic-standby',"SELECT pg_get_wal_replay_pause_state()",labs=True)=='paused')
        sql('academic',f"UPDATE di_lab.replication_probe SET value='after' WHERE id='{probe}'")
        lsn=sql('academic','SELECT pg_current_wal_lsn()')
        assert sql('academic',f"SELECT value FROM di_lab.replication_probe WHERE id='{probe}'")=='after'
        assert sql('academic-standby',f"SELECT value FROM di_lab.replication_probe WHERE id='{probe}'",labs=True)=='before'
        lag=int(sql('academic-standby',f"SELECT pg_wal_lsn_diff('{lsn}',pg_last_wal_replay_lsn())::bigint",labs=True))
        assert lag>0
        passed('Asynchronous standby is read-only; controlled replay pause produces a real stale read',probe=probe,targetLsn=lsn,lagBytes=lag,
            primary=sql('academic',"SELECT application_name,state,sync_state,sent_lsn,write_lsn,flush_lsn,replay_lsn FROM pg_stat_replication"),
            standby=sql('academic-standby','SELECT status,sender_host,latest_end_lsn FROM pg_stat_wal_receiver',labs=True))
    finally: sql('academic-standby','SELECT pg_wal_replay_resume()',labs=True)
    wait(lambda:sql('academic-standby',f"SELECT value FROM di_lab.replication_probe WHERE id='{probe}'",labs=True)=='after')
    try:
        command(LAB+['stop','academic-standby'])
        sql('academic',f"UPDATE di_lab.replication_probe SET value='after-restart' WHERE id='{probe}'")
    finally: command(LAB+['start','academic-standby'])
    wait(lambda:sql('academic-standby',f"SELECT value FROM di_lab.replication_probe WHERE id='{probe}'",labs=True)=='after-restart')
    passed('Standby resumes replay and catches up after stop/start; no promotion or automatic failover claimed',probe=probe)


def partitioning():
    data=ROOT/'labs/data/enrollments.csv'
    snapshot=sql('academic','COPY (SELECT id,user_id,course_id,status FROM enrollments ORDER BY id) TO STDOUT WITH CSV')
    data.write_text('enrollment_id,user_id,course_id,status\n'+snapshot+'\n',encoding='utf-8')
    expected=len(snapshot.splitlines())
    assert expected>0
    def run(*args): return json.loads(command(LAB+['run','--rm','--no-deps','data-lab',*args],timeout=180).stdout)
    imported=run('import','/data/enrollments.csv'); verified=run('verify'); scatter=run('scatter')
    assert verified['total']==scatter['total']==expected
    assert all(c>0 for c in verified['nodeCounts']),verified
    sample_id=int(snapshot.splitlines()[0].split(',')[0]);addressed=run('find',str(sample_id))
    assert addressed['found'] and addressed['nodesContacted']==1
    # Compare the distributed reduction with the actual source aggregation.
    source={r.split('|')[0]+':'+r.split('|')[1]:int(r.split('|')[2]) for r in sql('academic','SELECT course_id,status,count(*) FROM enrollments GROUP BY course_id,status ORDER BY course_id,status').splitlines()}
    assert scatter['groups']==source
    passed('One logical enrollment snapshot physically distributed across two PG nodes with addressed find and scatter/gather',imported=imported,verified=verified,scatter=scatter,addressed=addressed,
        snapshotSha256=hashlib.sha256(data.read_bytes()).hexdigest(),nodeIndexes=[sql(f'shard-{i}-db',"SELECT indexdef FROM pg_indexes WHERE tablename='enrollment_read_model'",labs=True) for i in range(2)])


def kafka_partitions():
    suffix=uuid.uuid4().hex[:12];topic='di.partition.'+suffix;group='di-workers-'+suffix
    kafka=DC+['exec','-T','kafka']
    command(kafka+['/opt/kafka/bin/kafka-topics.sh','--bootstrap-server','kafka:29092','--create','--topic',topic,'--partitions','2','--replication-factor','1'])
    workers=[]
    def describe(): return command(kafka+['/opt/kafka/bin/kafka-consumer-groups.sh','--bootstrap-server','kafka:29092','--group',group,'--describe','--members','--verbose']).stdout
    def members(text): return [x.split() for x in text.splitlines() if x.startswith(group+' ')]
    def stop_worker(i):
        command(kafka+['sh','-c',f'if test -f /tmp/{suffix}-{i}.pid; then kill -TERM "$(cat /tmp/{suffix}-{i}.pid)"; fi'],check=False)
    try:
        for i in range(2):
            args=kafka+['sh','-c',f'echo $$ > /tmp/{suffix}-{i}.pid; exec /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:29092 --topic {topic} --group {group} --from-beginning --consumer-property client.id=di-worker-{i} --consumer-property auto.commit.interval.ms=200 --property print.key=true --property print.partition=true --property print.offset=true --timeout-ms 60000']
            workers.append(subprocess.Popen(args,cwd=ROOT,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,encoding='utf-8',errors='replace'))
            RUN['commands'].append({'backgroundArgs':args})
        assignments=wait(lambda:(t if len(members(t:=describe()))==2 and all(int(r[4])==1 for r in members(t)) else None),description='two consumer members own one partition each')
        lines=''.join(f'{key}:v={v}\n' for v in range(5) for key in range(1,7))
        command(kafka+['/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','kafka:29092','--topic',topic,'--property','parse.key=true','--property','key.separator=:'],lines)
        def lag_zero():
            t=command(kafka+['/opt/kafka/bin/kafka-consumer-groups.sh','--bootstrap-server','kafka:29092','--group',group,'--describe']).stdout
            rows=[x.split() for x in t.splitlines() if x.startswith(group+' ')]
            return len(rows)==2 and all(r[5]=='0' for r in rows)
        wait(lag_zero,description='first partition batch consumed')
        stop_worker(0);workers[0].communicate(timeout=20)
        rebalanced=wait(lambda:(t if len(members(t:=describe()))==1 and int(members(t)[0][4])==2 else None),description='remaining worker assigned both partitions')
        command(kafka+['/opt/kafka/bin/kafka-console-producer.sh','--bootstrap-server','kafka:29092','--topic',topic,'--property','parse.key=true','--property','key.separator=:'],''.join(f'{key}:v=5\n' for key in range(1,7)))
        wait(lag_zero,description='post-rebalance batch consumed')
    finally:
        for i in range(len(workers)): stop_worker(i)
    output=[]
    for worker in workers:
        # communicate() caches earlier captured output, including the stopped worker.
        stdout,stderr=worker.communicate(timeout=25);output.append(stdout)
        RUN['commands'].append({'workerOutput':stdout,'workerErrors':stderr,'exitCode':worker.returncode})
    parsed=[]
    for line in '\n'.join(output).splitlines():
        match=re.match(r'Partition:(\d+)\s+Offset:(\d+)\s+(\d+)\s+v=(\d+)',line)
        if match: parsed.append(tuple(map(int,match.groups())))
    coordinates={(p,o) for p,o,_,_ in parsed}
    assert len(coordinates)==36,(len(coordinates),output)
    assert {p for p,_,_,_ in parsed}=={0,1}
    for key in range(1,7):
        rows=sorted({(p,o,v) for p,o,k,v in parsed if k==key})
        assert len({p for p,_,_ in rows})==1
        assert [v for _,_,v in rows]==list(range(6))
    passed('Two real same-group consumer instances share keyed partitions, preserve key order and rebalance',topic=topic,group=group,initialAssignments=assignments,afterStopAssignments=rebalanced,records=parsed)


def crash_windows():
    def completion_offset():
        text=command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-consumer-groups.sh','--bootstrap-server','kafka:29092','--group','certificate-service-v1','--describe']).stdout
        rows=[line.split() for line in text.splitlines() if line.startswith('certificate-service-v1 ')]
        return int(rows[0][3]) if rows and rows[0][3].isdigit() else -1
    # Publish acknowledgment before outbox commit: block the UPDATE after send.get().
    f=fixture();student=f['students'][0]
    wait(lambda:scalar('academic','SELECT count(*) FROM outbox WHERE published_at IS NULL')==0)
    try:
        sql('academic',f"""CREATE OR REPLACE FUNCTION di_delay_mark() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN IF (NEW.payload::jsonb->>'userId')::bigint={student} AND NEW.published_at IS NOT NULL THEN PERFORM pg_sleep(45); END IF; RETURN NEW; END $$;
        CREATE TRIGGER di_delay_mark BEFORE UPDATE ON outbox FOR EACH ROW EXECUTE FUNCTION di_delay_mark();""")
        enrollment=enroll(f)
        wait(lambda:scalar('academic',"SELECT count(*) FROM pg_stat_activity WHERE wait_event='PgSleep' AND query LIKE 'UPDATE outbox%'")>0,description='relay in post-ack mark delay')
        wait(lambda:projection(enrollment,'ENROLLED'))
        payload=json.loads(sql('academic',f"SELECT payload FROM outbox WHERE event_key='{enrollment}'"))
        command(DC+['kill','-s','SIGKILL','academic-service'])
        assert scalar('academic',f"SELECT count(*) FROM outbox WHERE event_id='{payload['eventId']}' AND published_at IS NULL")==1
        passed('Forced producer crash after Kafka ack leaves unpublished outbox while downstream effect already exists',enrollment=enrollment,eventId=payload['eventId'])
    finally:
        sql('academic','DROP TRIGGER IF EXISTS di_delay_mark ON outbox; DROP FUNCTION IF EXISTS di_delay_mark()')
        command(DC+['start','academic-service'])
    wait(lambda:api('academic','/actuator/health/readiness',log=False)[0]==200,180)
    wait(lambda:scalar('academic',f"SELECT count(*) FROM outbox WHERE event_id='{payload['eventId']}' AND published_at IS NOT NULL")==1)
    # Force a subsequent marker, proving the earlier duplicate has passed the same partition.
    transition(f,enrollment,'STUDYING');wait(lambda:projection(enrollment,'STUDYING'))
    assert scalar('learning',f'SELECT count(*) FROM learning_plans WHERE enrollment_id={enrollment}')==1
    assert scalar('notification',f"SELECT count(*) FROM notifications WHERE event_id='{payload['eventId']}'")==1
    replayed=command(DC+['exec','-T','kafka','/opt/kafka/bin/kafka-console-consumer.sh','--bootstrap-server','kafka:29092','--topic','university.enrollment.v1','--from-beginning','--timeout-ms','2000'],check=False,timeout=20).stdout
    assert replayed.count(payload['eventId'])>=2
    passed('Outbox republish observed twice in real topic with no duplicate plan or same-event notification',enrollment=enrollment,topicCopies=replayed.count(payload['eventId']))
    # DB commit before offset commit: disconnect only the consumer's Kafka network,
    # preserving its independent DB network. Broker pause alone is insufficient:
    # a TCP-buffered commit from a killed client can be processed after broker resume.
    target=enroll(f);wait(lambda:projection(target,'ENROLLED'))
    transition(f,target,'STUDYING');wait(lambda:projection(target,'STUDYING'))
    lock=None;disconnected=False
    try:
        lock_sql='BEGIN; LOCK TABLE certificates IN ACCESS EXCLUSIVE MODE; SELECT pg_sleep(90) /* DI_OFFSET_LOCK */; ROLLBACK;'
        lock=subprocess.Popen(DC+['exec','-T','certificate-db','psql','-U','certificate','-d','certificate','-c',lock_sql],cwd=ROOT,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True)
        wait(lambda:scalar('certificate',"SELECT count(*) FROM pg_stat_activity WHERE query LIKE '%DI_OFFSET_LOCK%' AND wait_event='PgSleep'")>0)
        transition(f,target,'COMPLETED');wait(lambda:projection(target,'COMPLETED'))
        payload=completion_payload(target)
        wait(lambda:scalar('certificate',"SELECT count(*) FROM pg_stat_activity WHERE wait_event_type='Lock' AND query LIKE 'INSERT INTO certificates%'")>0,description='certificate listener blocked at insert')
        before_offset=completion_offset()
        container=command(DC+['ps','-q','certificate-service']).stdout.strip()
        command(['docker','network','disconnect',BUS_NAME,container]);disconnected=True
        networks=json.loads(command(['docker','inspect','--format','{{json .NetworkSettings.Networks}}',container]).stdout)
        assert BUS_NAME not in networks and any('certificate-private' in name for name in networks)
        sql('certificate',"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE query LIKE '%DI_OFFSET_LOCK%' AND wait_event='PgSleep' AND pid<>pg_backend_pid()")
        wait(lambda:scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==1,description='business DB committed while Kafka network disconnected')
        assert scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={target}')==1
        command(DC+['kill','-s','SIGKILL','certificate-service'])
        after_offset=completion_offset()
        assert after_offset==before_offset
        passed('Forced consumer crash after DB/inbox commit with offset still uncommitted',enrollment=target,eventId=payload['eventId'],committedOffsetBefore=before_offset,committedOffsetAfterKill=after_offset,kafkaNetworkDisconnected=disconnected)
    finally:
        sql('certificate',"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE query LIKE '%DI_OFFSET_LOCK%' AND wait_event='PgSleep' AND pid<>pg_backend_pid()",check=False)
        if lock: lock.communicate(timeout=10)
        # Recreate from declared networks; a simple start may retain manual disconnection.
        command(DC+['up','-d','--no-deps','--force-recreate','--wait','--wait-timeout','180','certificate-service'],timeout=210)
    wait(lambda:api('certificate','/actuator/health/readiness',log=False)[0]==200,180)
    barrier=dict(payload,eventId=str(uuid.uuid4()))
    publish('university.learning.v1',barrier,target)
    wait(lambda:scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{barrier['eventId']}'")==1)
    assert scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={target}')==1
    assert scalar('certificate',f"SELECT count(*) FROM inbox WHERE event_id='{payload['eventId']}'")==1
    passed('Consumer replay followed by barrier retains one certificate and one original receipt',enrollment=target)


def recover():
    command(DC+['unpause','kafka'],check=False)
    sql('academic',"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE wait_event='PgSleep' AND query LIKE 'UPDATE outbox%' AND pid<>pg_backend_pid(); DROP TRIGGER IF EXISTS di_delay_mark ON outbox; DROP FUNCTION IF EXISTS di_delay_mark(); DROP TRIGGER IF EXISTS di_fail_outbox ON outbox; DROP FUNCTION IF EXISTS di_fail_outbox()",check=False)
    sql('certificate',"SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE wait_event='PgSleep' AND query LIKE '%DI_OFFSET_LOCK%' AND pid<>pg_backend_pid(); DROP TRIGGER IF EXISTS di_fail_certificate ON certificates; DROP FUNCTION IF EXISTS di_fail_certificate()",check=False)
    command(DC+['start','academic-db','learning-db','certificate-db','notification-db','kafka'])
    command(DC+['start','academic-service','learning-service','certificate-service','notification-service'])
    command(DC+['up','-d','--no-deps','--force-recreate','--wait','--wait-timeout','180','certificate-service'],timeout=210)
    sql('academic-standby','SELECT pg_wal_replay_resume()',check=False,labs=True)
    healthy()


def reconcile():
    # Explicit operator reconciliation, not a new automatic DLT consumer.
    completed=[int(x) for x in sql('academic',"SELECT id FROM enrollments WHERE status='COMPLETED' ORDER BY id").splitlines()]
    recovered=[]
    for enrollment in completed:
        if scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}'):
            continue
        assert projection(enrollment,'COMPLETED')
        source=sql('academic',f'SELECT user_id,course_id FROM enrollments WHERE id={enrollment}')
        registry=sql('certificate',f'SELECT user_id,course_id FROM enrollment_registry WHERE enrollment_id={enrollment}')
        assert source==registry
        payload=completion_payload(enrollment)
        assert f"{payload['userId']}|{payload['courseId']}"==source
        publish('university.learning.v1',payload,enrollment)
        wait(lambda:scalar('certificate',f'SELECT count(*) FROM certificates WHERE enrollment_id={enrollment}')==1)
        recovered.append({'enrollment':enrollment,'originalEventId':payload['eventId']})
    passed('Explicit operator replay restores only verified missing completed certificates',recovered=recovered)


def final_snapshot():
    def rows(service,query): return json.loads(sql(service,"SELECT COALESCE(json_agg(t),'[]'::json) FROM ("+query+") t"))
    source=rows('academic','SELECT id,user_id,course_id,status FROM enrollments ORDER BY id')
    def aligned():
        learning=rows('learning','SELECT enrollment_id AS id,user_id,course_id,status FROM learning_plans ORDER BY enrollment_id')
        registry=rows('certificate','SELECT enrollment_id AS id,user_id,course_id,status FROM enrollment_registry ORDER BY enrollment_id')
        return (learning,registry) if source==learning==registry else None
    learning,registry=wait(aligned,description='all business projections match')
    certs=rows('certificate','SELECT certificate_id,enrollment_id,user_id,course_id FROM certificates ORDER BY enrollment_id')
    by_id={r['id']:r for r in source}
    for cert in certs:
        original=by_id[cert['enrollment_id']]
        assert original['status']=='COMPLETED' and original['user_id']==cert['user_id'] and original['course_id']==cert['course_id']
    for row in source:
        assert len([c for c in certs if c['enrollment_id']==row['id']])==int(row['status']=='COMPLETED')
    wait(lambda:scalar('academic','SELECT count(*) FROM outbox WHERE published_at IS NULL')==0)
    wait(lambda:scalar('learning','SELECT count(*) FROM outbox WHERE published_at IS NULL')==0)
    healthy()
    containers=command(LAB+['--profile','test','ps','--format','json']).stdout
    assert sql('academic-standby','SELECT pg_is_in_recovery()',labs=True)=='t'
    lsn=sql('academic','SELECT pg_current_wal_lsn()')
    wait(lambda:sql('academic-standby',f"SELECT pg_last_wal_replay_lsn()>='{lsn}'::pg_lsn",labs=True)=='t',description='standby reaches snapshot LSN')
    notices=rows('notification','SELECT id,event_id,enrollment_id,user_id,message FROM notifications ORDER BY id')
    passed('All source rows, both projections, completed certificates and running databases verified',academic=source,learning=learning,registry=registry,certificates=certs,notifications=notices,containers=containers,standbyTargetLsn=lsn)


STAGES={'health':healthy,'inventory':inventory,'queries':queries,'transactions':transactions,'evolution':evolution,
    'load':None,'labs-start':labs_start,'replication':replication,'partitioning':partitioning,'kafka-partitions':kafka_partitions,'crash-windows':crash_windows,'recover':recover,'conflict':conflict,'invalid':invalid,'reconcile':reconcile,'snapshot':final_snapshot}

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage',choices=STAGES)
    parser.add_argument('--requests',type=int,default=300)
    args=parser.parse_args()
    config=json.loads(command(DC+['config','--format','json']).stdout)
    # The expanded config can contain local secrets: do not retain it in evidence.
    RUN['commands'].pop()
    if config['name']!='digital-university-data-intensive' and not config['name'].startswith('du-di-'):
        raise SystemExit('Refusing fault experiments outside the isolated data-intensive project')
    PORTS={s:int(config['services'][s+'-service']['ports'][0]['published']) for s in ['academic','learning','certificate','notification']}
    BUS_NAME=config['networks']['bus']['name']
    try:
        head=command(['git','rev-parse','HEAD'],check=False).stdout.strip() or 'archive / no Git metadata'
    except OSError:
        head='archive / Git unavailable'
    RUN.update(stage=args.stage,project=config['name'],ports=PORTS,sourceHead=head)
    try:
        if args.stage=='load': load(args.requests)
        else: STAGES[args.stage]()
        RUN['status']='PASS'
    except Exception as error:
        RUN.update(status='FAIL',error=repr(error))
        raise
    finally:
        RUN['finishedUtc']=datetime.now(timezone.utc).isoformat()
        stamp=RUN['startedUtc'].replace(':','').replace('.','')
        target=OUT/'runs'/f'{args.stage}-{stamp}.json';target.parent.mkdir(exist_ok=True)
        target.write_text(json.dumps(RUN,ensure_ascii=False,indent=2),encoding='utf-8')
        (OUT/f'{args.stage}.json').write_text(json.dumps(RUN,ensure_ascii=False,indent=2),encoding='utf-8')
        print('Evidence:',target.relative_to(ROOT),flush=True)
