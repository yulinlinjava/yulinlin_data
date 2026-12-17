package com.yulinlin.data.mcp.tools.data;

import com.yulinlin.data.mcp.api.prompt.*;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.List;
import java.util.Map;

/**
 * 数据工具的内置提示词模板。服务端统一要求 {@code prompt:<name>:get}，并且调用方能调用模板用到的每个工具
 * （例如没有注册 data.execute 时看不到 data.safe_modify）。数据源组的读写权限仍在调用工具时校验。
 */
public final class DataPrompts implements PromptProvider {
    public static final String SAFE_MODIFY = "data.safe_modify";
    public static final String ANALYZE_TABLE = "data.analyze_table";

    private static final PromptDescriptor SAFE_MODIFY_PROMPT = new PromptDescriptor(SAFE_MODIFY, "安全修改数据",
            "按“确认表结构 → 预演 → 告知影响行数并等待确认 → 带预期行数正式执行”的流程修改 JDBC 数据",
            List.of(new PromptArgument("group", "要修改的数据源组（data.sources 中 writable=true 的组）", true),
                    new PromptArgument("change", "要做的修改，用自然语言描述，例如“把 2026-11 之前未支付的订单状态改为 closed”", true)));
    private static final PromptDescriptor ANALYZE_TABLE_PROMPT = new PromptDescriptor(ANALYZE_TABLE, "分析表数据",
            "先确认表结构和字段含义，再用聚合查询分析一张表 / 一个索引的数据，给出有依据的结论",
            List.of(new PromptArgument("group", "数据源组（data.sources 中的 group）", true),
                    new PromptArgument("table", "表名或索引名", true),
                    new PromptArgument("question", "想回答的问题，不填则做概况分析（数据量、分布、空值、异常值）", false)));

    @Override
    public List<PromptDescriptor> list(Subject subject) { return List.of(SAFE_MODIFY_PROMPT, ANALYZE_TABLE_PROMPT); }

    @Override
    public boolean handles(String name) { return SAFE_MODIFY.equals(name) || ANALYZE_TABLE.equals(name); }

    @Override
    public List<String> requiredTools(String name) {
        return switch (name) {
            case SAFE_MODIFY -> List.of("data.schema", "data.query", "data.execute");
            case ANALYZE_TABLE -> List.of("data.schema", "data.query");
            default -> List.of();
        };
    }

    @Override
    public PromptResult get(Subject subject, String name, Map<String, String> arguments) {
        return switch (name) {
            case SAFE_MODIFY -> new PromptResult(SAFE_MODIFY_PROMPT.description(), List.of(PromptMessage.user(safeModify(
                    required(arguments, "group"), required(arguments, "change")))));
            case ANALYZE_TABLE -> new PromptResult(ANALYZE_TABLE_PROMPT.description(), List.of(PromptMessage.user(analyzeTable(
                    required(arguments, "group"), required(arguments, "table"), optional(arguments, "question")))));
            default -> throw new IllegalArgumentException("未知提示词: " + name);
        };
    }

    static String safeModify(String group, String change) {
        return """
                请在数据源组 %s 上完成下面的数据修改：
                %s

                严格按以下步骤进行，任何一步不满足都停下来问我：
                1. 用 data.sources 确认该组 writable=true，并记下数据库产品（决定 SQL 方言）。
                2. 用 data.schema 查看涉及的表，确认表名、字段、主键和注释含义，不要猜测。
                3. 用 data.query 查出将被修改的数据（先 count，再抽样几行），确认条件只命中预期的数据。
                4. 用 data.execute 以 dryRun=true 预演全部语句：UPDATE / DELETE 必须带 WHERE，值一律用 #{名称} 参数；在同一事务末尾加查询语句核对修改结果。
                5. 把预演得到的 totalAffectedRows、抽样前后对比和将要执行的 SQL 告诉我，等我明确同意。
                6. 得到同意后用 dryRun=false 正式执行，expectAffectedRows 填预演得到的行数；如果工具支持 requestId，带上一个新的编号。
                7. 执行失败、实际行数与预期不符或结果未知（OUTCOME_UNKNOWN）时不要自动重试，先用 data.query 核对数据，再告诉我现状。
                """.formatted(group, change);
    }

    static String analyzeTable(String group, String table, String question) {
        String goal = question == null
                ? "做一个概况分析：数据量、时间范围、主要字段的取值分布、空值和明显的异常值。"
                : "回答这个问题：" + question;
        return """
                请分析数据源组 %s 中的 %s。%s

                步骤：
                1. 用 data.sources 确认该组的类型和数据库产品（决定 SQL 方言或 ES 命令写法）。
                2. 用 data.schema 查看字段、类型和注释，弄清每个字段的含义和状态值；含义不明的字段先问我，不要猜。
                3. 先用 count 了解数据量，再用 group by / 聚合查询计算指标，不要把大量原始行拉回来自己算。
                4. data.query 结果 truncated=true 时说明数据不完整，改用聚合或加条件；数据量大或需要跨表、跨数据源计算时，如果可以使用 data.analyze，就在服务端完成计算。
                5. 结论里写明依据的查询和数字；数据不足以得出结论时直接说明。
                """.formatted(group, table, goal);
    }

    private static String required(Map<String, String> arguments, String name) {
        String value = optional(arguments, name);
        if (value == null) throw new IllegalArgumentException("缺少必填参数: " + name);
        return value;
    }

    private static String optional(Map<String, String> arguments, String name) {
        String value = arguments.get(name);
        return value == null || value.isBlank() ? null : value.trim();
    }
}
