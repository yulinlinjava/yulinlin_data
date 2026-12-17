package com.yulinlin.data.mcp.auth;

import com.yulinlin.data.mcp.api.error.McpException;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.Permission;
import com.yulinlin.data.mcp.auth.support.McpTestSupport;
import com.yulinlin.data.mcp.auth.token.*;
import com.yulinlin.data.mcp.auth.token.McpTokenService.IssueRequest;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

/** 移植自旧 mcp 模块 McpTokenAuthenticatorTest 的主要用例。 */
class TokenAuthenticatorTest extends McpTestSupport {
    static int status(Runnable action) { return assertThrows(McpException.class, action::run).status(); }

    @Test void tokenFormatIsParsedByFixedLengthAndForeignTokensAreSkipped() {
        var secret = McpTokenCodec.newSecret();
        assertEquals(43, secret.length());
        var parsed = McpTokenCodec.parse(McpTokenCodec.format("abc123def456", secret));
        assertEquals("abc123def456", parsed.keyId());
        assertEquals(secret, parsed.secret());
        for (var bad : List.of("ylmcp_short", "ylmcp_ABC123DEF456_" + secret, "other_abc123def456_" + secret, "ylmcp_abc123def456-" + secret))
            assertNull(McpTokenCodec.parse(bad), bad);
        var env = new TokenEnv();
        assertNull(env.authenticator.authenticate(request(null)));
        assertNull(env.authenticator.authenticate(request("some-other-jwt")));
        assertEquals(401, status(() -> env.login("some-other-jwt")));
        var twice = request("x").header("Authorization", "Bearer y");
        assertEquals(401, status(() -> env.authenticator.authenticate(twice)));
    }

    @Test void validTokenYieldsSubjectWithScopeAndAttributes() {
        var env = new TokenEnv();
        var issued = env.service.issue(env.actor(ADMIN), new IssueRequest("client", null, "reader", null, List.of("echo"), Map.of("netdisk.root", "/a"), null, null));
        var subject = env.login(issued.token());
        assertEquals(TokenAuthenticator.TYPE, subject.credential().type());
        assertEquals(issued.credential().id(), subject.credentialId());
        assertEquals("reader", subject.accountId());
        assertEquals(List.of("tool:echo:invoke"), subject.scope().entries());
        assertTrue(subject.scope().covers(Permission.tool("echo"), false));
        assertEquals("/a", subject.credential().attributes().get("netdisk.root"));
        var wrongSecret = McpTokenCodec.format(issued.credential().keyId(), McpTokenCodec.newSecret());
        assertEquals(401, status(() -> env.login(wrongSecret)));
        var unknownKey = McpTokenCodec.format("zzzzzzzzzzzz", McpTokenCodec.newSecret());
        assertEquals(401, status(() -> env.login(unknownKey)));
    }

    @Test void statusExpiryAccountPermissionAndGlobalSwitchAreEnforced() {
        var active = new AtomicBoolean(true);
        var env = new TokenEnv(new TestAuthorizer(), new TestAccounts(id -> active.get() ? Account.of(id) : null), null);
        var issued = env.service.issue(env.actor(ADMIN), new IssueRequest("temp", null, null, 5000L, null, null, null, null));
        String token = issued.token(), id = issued.credential().id();
        assertNotNull(env.login(token));
        env.service.disable(env.actor(ADMIN), id);
        assertEquals(401, status(() -> env.login(token)));
        env.service.enable(env.actor(ADMIN), id);
        active.set(false);
        assertEquals(401, status(() -> env.login(token)));
        active.set(true);
        env.authorizer.use = false;
        assertEquals(401, status(() -> env.login(token)));
        env.authorizer.use = true;
        env.auth.enable(false);
        assertEquals(403, status(() -> env.login(token)));
        env.auth.enable(true);
        env.time.now = 5000;
        assertEquals(401, status(() -> env.login(token)));
        env.time.now = 1000;
        env.service.revoke(env.actor(ADMIN), id);
        assertEquals(401, status(() -> env.login(token)));
    }

    @Test void rotationKeepsOldSecretOnlyDuringGracePeriod() {
        var env = new TokenEnv();
        var first = env.issue(ADMIN, "client", null);
        var id = first.credential().id();
        var second = env.service.rotate(env.actor(ADMIN), id, 60);
        assertEquals(first.credential().keyId(), second.credential().keyId());
        assertNotEquals(first.token(), second.token());
        assertEquals(61_000, second.credential().previousExpiresAt());
        assertNotNull(env.login(first.token()));
        assertNotNull(env.login(second.token()));
        env.time.now = 61_000;
        assertEquals(401, status(() -> env.login(first.token())));
        assertNotNull(env.login(second.token()));
    }

    @Test void ipRulesRejectOtherAddresses() {
        var env = new TokenEnv();
        var issued = env.service.issue(env.actor(ADMIN), new IssueRequest("ip", null, null, null, null, null, List.of("10.0.0.0/8"), null));
        assertEquals(403, status(() -> env.auth.authenticate(request(issued.token()).remote("192.168.1.1"))));
        assertNotNull(env.auth.authenticate(request(issued.token()).remote("10.1.2.3")));
    }
}
