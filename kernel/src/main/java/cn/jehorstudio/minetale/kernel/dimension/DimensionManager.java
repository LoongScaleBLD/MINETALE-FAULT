package cn.jehorstudio.minetale.kernel.dimension;

import cn.jehorstudio.minetale.kernel.dimension.event.PlayerJoinUnderground;
import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.actor.KernelGroup;
import cn.jehorstudio.minetale.kernel.actor.player.events.PlayerJoinEvent;
import cn.jehorstudio.minetale.kernel.lib.save.DataSlot;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import org.greenrobot.eventbus.Subscribe;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DimensionManager extends KernelGroup{
    private final Map<UUID, DimensionProfile> profiles = new HashMap<>();

    public DimensionManager(){
    }

    public Map<UUID, DimensionProfile> profiles(){return Map.copyOf(profiles);}

    public static final String PREFIX = "profile.";

    @Subscribe
    public void initialManager(PlayerJoinEvent event){
        var save = KernelRuntime.current().bindings().capability(SaveAccess.class);

        String profileUUIDString = save.readString(DataSlot.PLAYER,event.playerID()+PREFIX+"UUID", null);
        DimensionProfile profile;

        if (profileUUIDString==null){
            profile=createNewProfile();
        }else {
            UUID profileID=UUID.fromString(profileUUIDString);
            profile=loadExistProfile(event.playerID(), profileID);
        }

        profiles.putIfAbsent(event.playerID(), profile);
    }

    @Subscribe
    public void joinUnderground(PlayerJoinUnderground event){
        profiles.put(event.playerID(), event.profile());
    }

    public DimensionProfile createNewProfile(){
        return new DimensionProfile(UUID.randomUUID());
    }

    public DimensionProfile loadExistProfile(UUID playerID, UUID profileID){
        return new DimensionProfile(profileID);
    }
}
