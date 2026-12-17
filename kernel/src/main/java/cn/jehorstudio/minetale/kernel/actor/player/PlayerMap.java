package cn.jehorstudio.minetale.kernel.actor.player;

import cn.jehorstudio.minetale.kernel.LogMineTale;

import java.util.HashMap;
import java.util.UUID;

public class PlayerMap {
    private final HashMap<UUID, Player> map = new HashMap<>();

    public void joinPlayer(UUID playerID, Player player){
        map.putIfAbsent(playerID, player);
        LogMineTale.LOGGER.info("Kernel 接收了一个玩家：{}", playerID);
    }

    public void removePlayer(UUID playerID){
        map.remove(playerID);
        LogMineTale.LOGGER.info("Kernel 清退了一个玩家：{}", playerID);
    }

    public Player getFromUUID(UUID playerID){
        return map.get(playerID);
    }
}
