package cn.jehorstudio.minetale.kernel.lib.key;

public enum InputKey {
    USE,
    CANCEL,

    /**移动方向键，但不是直接映射MC的移动键，而是注册成MINETALE的自定义按键，默认与MC相同。<p>一些玩家可能更习惯UT原版的↑↓←→操作方式，这样他们可以自己改按键*/
    FORWARD,
    BACK,
    LEFT,
    RIGHT,
    UP,
    DOWN,

    BATTLE_TEST
    ;
}
