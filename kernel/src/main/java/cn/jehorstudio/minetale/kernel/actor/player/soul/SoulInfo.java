package cn.jehorstudio.minetale.kernel.actor.player.soul;

import cn.jehorstudio.minetale.kernel.KernelRuntime;
import cn.jehorstudio.minetale.kernel.lib.save.DataSlot;
import cn.jehorstudio.minetale.kernel.lib.save.SaveAccess;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.UUID;

public class SoulInfo {
    public enum States{
        IN_PLAYER,
        IN_SPACE
        ;
        public static States saveKey(int key){
            return switch (key) {
                case 1 -> IN_PLAYER;
                case 2 -> IN_SPACE;
                default -> null;
            };
        }
        public static int saveValue(States state){
            return switch (state){
                case IN_PLAYER -> 1;
                case IN_SPACE -> 2;
            };
        }
    }

    public enum Colors{
        RED(new Vector3f(1.0f,0f,0f)),
        BLUE(new Vector3f(0f,0f,1.0f))
        ;

        private final Vector3f color;

        Colors(Vector3f color){
            this.color=color;
        }

        public Vector3fc color(){return color;}

        public static Colors saveKey(int key){
            return switch (key) {
                case 1 -> RED;
                case 2 -> BLUE;
                default -> null;
            };
        }
        public static int saveValue(Colors color){
            return switch (color){
                case RED -> 1;
                case BLUE -> 2;
            };
        }
    }

    private final SaveAccess save = KernelRuntime.current().bindings().capability(SaveAccess.class);

    SoulInfo(UUID playerID){
        this.ownerID=playerID;

        state=States.saveKey(save.readInt(DataSlot.PLAYER,playerID+".soul_state",1));

        color=Colors.saveKey(save.readInt(DataSlot.PLAYER, ownerID+"soul_color",1));

        activated=true;//TODO：当前阶段恒为true，待后续增加生效时机
    }

    private States state;

    public void setState(States state){
        this.state=state;
        save.writeInt(DataSlot.PLAYER,ownerID+".soul_state",States.saveValue(state));
    }

    public States state() {return state;}

    private Colors color;

    public void setColor(Colors color){
        this.color=color;
        save.writeInt(DataSlot.PLAYER, ownerID+".soul_color",Colors.saveValue(color));
    }

    public Colors color(){return color;}

    private boolean activated;
    public boolean activation(){return activated;}
    public void setActivation(boolean activation){activated=activation;}

    private final UUID ownerID;
    public UUID ownerID(){return ownerID;}
}
