package com.yulinlin.data.security.risk;

import com.yulinlin.data.jdbc.postgresql.PostgresqlSession;
import com.yulinlin.data.security.risk.RiskModels.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.postgresql.ds.PGSimpleDataSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Uses a fresh schema in an explicitly supplied test PostgreSQL instance. */
@EnabledIfSystemProperty(named="pg.test.url",matches="jdbc:postgresql:.*")
class RiskPostgresqlIntegrationTest extends OrmTestSupport {
    @Test void schemaBatchCrudRecoveryAndCleanup() throws Exception {
        var source=new PGSimpleDataSource();
        source.setURL(System.getProperty("pg.test.url"));
        source.setUser(System.getProperty("pg.test.user","postgres"));
        source.setPassword(System.getProperty("pg.test.password",""));
        String schema="risk_test_"+UUID.randomUUID().toString().replace("-","");
        try(var connection=source.getConnection();var ddl=connection.createStatement()) { ddl.execute("CREATE SCHEMA "+schema); }
        source.setCurrentSchema(schema);
        try {
            var p=RiskServiceTest.config();
            var db=new com.yulinlin.data.jdbc.postgresql.PostgresqlProperties();
            db.setSchemaMode(com.yulinlin.data.core.schema.SchemaMode.CREATE);
            var auto=new com.yulinlin.data.jdbc.postgresql.PostgresqlAutoConfiguration();
            var session=auto.postgresqlSession(source,auto.postgresqlSessionFactory(db),db);
            install(session);
            var store=new OrmBehaviorStore(p);
            store.initialize();store.initialize();
            var result=new Decision(true,Status.OBSERVING,0,List.of());
            var event=new Event("stable",RiskServiceTest.USER,"video",1000,result);
            store.writeEvents(List.of(event));store.writeEvents(List.of(event));
            assertEquals(1,store.history(RiskServiceTest.USER,0,2000,0,10).size());
            State state=OrmBehaviorStoreTest.state(2,1000,0);
            store.writeSnapshot(new Snapshot(state));
            store.writeSnapshot(new Snapshot(OrmBehaviorStoreTest.state(1,0,0)));
            var restored=new ArrayList<Restored>();store.restore(0,10,restored::add);
            assertEquals(2,restored.getFirst().state().version());
            assertEquals(state,restored.getFirst().state());
            store.cleanup(3000,3000);
            assertTrue(store.history(RiskServiceTest.USER,0,3000,0,10).isEmpty());
        } finally {
            try(var connection=source.getConnection();var ddl=connection.createStatement()) { ddl.execute("DROP SCHEMA "+schema+" CASCADE"); }
        }
    }
}

