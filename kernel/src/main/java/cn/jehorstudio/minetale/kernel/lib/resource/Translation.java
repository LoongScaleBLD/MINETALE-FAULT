package cn.jehorstudio.minetale.kernel.lib.resource;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Kernel翻译表收集中枢
 * 官方只维护两种语言：中文和English
 * */
public class Translation {
    private static final Map<String, String> ZH_CN = new LinkedHashMap<>();
    private static final Map<String, String> EN_US = new LinkedHashMap<>();

    private Translation(){}

    public static void register(String key, String zhCN, String enUS){
        ZH_CN.put(key,zhCN);
        EN_US.put(key,enUS);
    }

    public static Map<String, String> get(String language){
        return switch (language){
            case "zh_cn" -> Map.copyOf(ZH_CN);
            case "en_us" -> Map.copyOf(EN_US);
            default -> Map.of();
        };
    }
}
