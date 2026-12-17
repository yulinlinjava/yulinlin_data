package com.yulinlin.data.mcp.store;

import com.yulinlin.data.mcp.api.contract.IdempotencyStoreContract;
import com.yulinlin.data.mcp.api.store.IdempotencyStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

class OrmIdempotencyStoreContractTest extends IdempotencyStoreContract {
    private OrmTestDatabase database;

    @BeforeEach void open() { database = new OrmTestDatabase(); }
    @AfterEach void close() { database.close(); }

    @Override protected IdempotencyStore store(String applicationId) {
        var store = new OrmIdempotencyStore(OrmTestDatabase.JSON, applicationId, OrmTestDatabase.GROUP);
        store.initialize();
        return store;
    }
}
