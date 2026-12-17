package cn.jehorstudio.minetale.kernel.actor.player;

import org.joml.Quaterniondc;
import org.joml.Vector3dc;

import java.util.UUID;

public class PlayerInfo {
    private final UUID playerID;
    public UUID playerID(){return playerID;}

    PlayerInfo(UUID playerID){this.playerID=playerID;}

    PlayerPhysicsSnapshot physicsSnapshot;
    public PlayerPhysicsSnapshot physicsSnapshot(){return physicsSnapshot;}
    public record PlayerPhysicsSnapshot(
            Vector3dc position,
            Vector3dc velocity,
            Quaterniondc bodyRotation,
            Quaterniondc viewerRotation
    ){};
}
