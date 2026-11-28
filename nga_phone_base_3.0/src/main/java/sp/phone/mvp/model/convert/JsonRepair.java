package sp.phone.mvp.model.convert;

/**
 * NGA 服务端偶尔会把 read.php 的 JSON 响应截断（例如楼层数据生成中断），
 * 末尾停在字符串或半个字段名上，fastjson 会直接抛 ArrayIndexOutOfBoundsException。
 *
 * 这里做两件事：
 * 1. 把字符串里未转义的控制字符替换成空格（否则解析器会拒绝）；
 * 2. 扫描括号深度，回退到最后一个“结构完整”的位置，并补齐缺少的右花括号。
 *
 * 解析结果只包含截断前完整的楼层，但至少不会整页白屏。
 */
public final class JsonRepair {

    private JsonRepair() {
    }

    public static String repair(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        int depth = 0;
        boolean inStr = false;
        boolean esc = false;
        int lastSafe = -1;
        int lastDepth = 0;

        StringBuilder sb = new StringBuilder(s.length() + 32);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (esc) {
                    esc = false;
                    sb.append(c);
                } else if (c == '\\') {
                    esc = true;
                    sb.append(c);
                } else if (c == '"') {
                    inStr = false;
                    sb.append(c);
                } else if (c < 0x20) {
                    sb.append(' ');
                } else {
                    sb.append(c);
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
                sb.append(c);
            } else if (c == '{' || c == '[') {
                depth++;
                sb.append(c);
            } else if (c == '}' || c == ']') {
                depth--;
                sb.append(c);
                if (depth > 0) {
                    lastSafe = sb.length() - 1;
                    lastDepth = depth;
                }
            } else {
                sb.append(c);
            }
        }

        if (lastSafe < 0) {
            return null;
        }
        StringBuilder out = new StringBuilder(sb.substring(0, lastSafe + 1));
        for (int i = 0; i < lastDepth; i++) {
            out.append('}');
        }
        return out.toString();
    }
}
