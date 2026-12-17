package cn.jehorstudio.minetale.lib;

import cn.jehorstudio.minetale.MineTale;
import cn.jehorstudio.minetale.kernel.lib.item.ItemRegistry;
import cn.jehorstudio.minetale.kernel.lib.block.BlockRegistry;
import cn.jehorstudio.minetale.kernel.lib.resource.Translation;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

public final class LanguageProviderImplementation extends LanguageProvider {
    private final String language;

    public LanguageProviderImplementation(
            PackOutput output,
            String language
    ){
        super(output, MineTale.modid, language);
        this.language=language;
    }

    @Override
    protected void addTranslations(){
        Translation.get(language).forEach(this::add);
        ItemRegistry.all().forEach(item -> {
            var block = BlockRegistry.getByID(item.ID);
            if (item.asBlock && (block == null || !block.common)) return;
            String name = switch (language) {
                case "zh_cn" -> item.nameChinese;
                case "en_us" -> item.nameEnglish;
                default -> null;
            };
            if (name != null) {
                add((item.asBlock ? "block." : "item.") + item.ID.replace(':', '.').replace('/', '.'), name);
            }
        });
    }
}
