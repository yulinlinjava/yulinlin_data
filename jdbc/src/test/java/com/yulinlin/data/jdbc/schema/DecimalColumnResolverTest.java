package com.yulinlin.data.jdbc.schema;

import com.yulinlin.data.core.anno.JoinField;
import com.yulinlin.data.core.anno.TextTypeEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class DecimalColumnResolverTest {
    static class Entity {
        BigDecimal plain;
        @JoinField(precision = 12, scale = 2) BigDecimal money;
        @JoinField(precision = 5) BigDecimal narrow;
        @JoinField(scale = 4) BigDecimal rate;
        @JoinField(precision = 70) BigDecimal tooWide;
        @JoinField(precision = 4, scale = 6) BigDecimal scaleOverPrecision;
        @JoinField(precision = 10, textType = TextTypeEnum.varchar) BigDecimal mixed;
        @JoinField(scale = 2) Double notDecimal;
    }

    static DecimalColumnResolver.Definition resolve(String name) throws Exception {
        var field = Entity.class.getDeclaredField(name);
        return DecimalColumnResolver.resolve(field, field.getAnnotation(JoinField.class));
    }

    @Test
    void defaultsAndExplicitPrecision() throws Exception {
        assertEquals(new DecimalColumnResolver.Definition(38, 10), resolve("plain"));
        assertEquals(new DecimalColumnResolver.Definition(12, 2), resolve("money"));
        assertEquals(new DecimalColumnResolver.Definition(5, 5), resolve("narrow"));
        assertEquals(new DecimalColumnResolver.Definition(38, 4), resolve("rate"));
    }

    @Test
    void invalidConfigurationFailsAtStartup() {
        for (String name : new String[]{"tooWide", "scaleOverPrecision", "mixed", "notDecimal"}) {
            assertThrows(IllegalArgumentException.class, () -> resolve(name), name);
        }
    }
}
