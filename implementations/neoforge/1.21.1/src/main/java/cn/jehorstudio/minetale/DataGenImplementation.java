package cn.jehorstudio.minetale;

import cn.jehorstudio.minetale.lib.LanguageProviderImplementation;
import cn.jehorstudio.minetale.lib.block.datagen.BlockResourceProvider;
import cn.jehorstudio.minetale.lib.item.datagen.ItemResourceProvider;
import cn.jehorstudio.minetale.lib.model.geckolib.GeckolibResourceDatagen;
import cn.jehorstudio.minetale.lib.model.obj.ObjResourceDatagen;
import net.neoforged.neoforge.data.event.GatherDataEvent;

public class DataGenImplementation {
    private DataGenImplementation(){}

    public static void gatherData(GatherDataEvent event){

        var generator=event.getGenerator();
        var output= generator.getPackOutput();

        generator.addProvider(event.includeClient(), new BlockResourceProvider(output));

        generator.addProvider(
                event.includeClient(),
                new GeckolibResourceDatagen(output)
        );

        generator.addProvider(
                event.includeClient(),
                new ObjResourceDatagen(output, event.getExistingFileHelper())
        );

        generator.addProvider(
                event.includeClient(),
                new ItemResourceProvider(
                        output
                )
        );

        generator.addProvider(
                event.includeClient(),
                new LanguageProviderImplementation(output, "zh_cn")
        );

        generator.addProvider(
                event.includeClient(),
                new LanguageProviderImplementation(output,"en_us")
        );
    }
}
