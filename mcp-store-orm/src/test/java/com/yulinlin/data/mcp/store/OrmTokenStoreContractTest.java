package com.yulinlin.data.mcp.store;

import com.yulinlin.data.mcp.api.contract.TokenStoreContract;
import com.yulinlin.data.mcp.api.store.TokenStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

class OrmTokenStoreContractTest extends TokenStoreContract {
    private OrmTestDatabase database;

    @BeforeEach void open() { database = new OrmTestDatabase(); }
    @AfterEach void close() { database.close(); }

    @Override protected TokenStore store(String applicationId) {
        var store = new OrmTokenStore(OrmTestDatabase.JSON, applicationId, OrmTestDatabase.GROUP);
        store.initialize();
        return store;
    }
}
