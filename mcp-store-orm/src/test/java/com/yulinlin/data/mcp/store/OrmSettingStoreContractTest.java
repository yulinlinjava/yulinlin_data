package com.yulinlin.data.mcp.store;

import com.yulinlin.data.mcp.api.contract.SettingStoreContract;
import com.yulinlin.data.mcp.api.store.SettingStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

class OrmSettingStoreContractTest extends SettingStoreContract {
    private OrmTestDatabase database;

    @BeforeEach void open() { database = new OrmTestDatabase(); }
    @AfterEach void close() { database.close(); }

    @Override protected SettingStore store(String applicationId) {
        var store = new OrmSettingStore(OrmTestDatabase.JSON, applicationId, OrmTestDatabase.GROUP);
        store.initialize();
        return store;
    }
}
