package cn.jehorstudio.minetale.kernel.timeline;

public final class RenderClock {
    private long frame;
    private float partialStep;
    private double deltaTime;

    public void advanceFrame(float partialStep, double deltaTime){
        frame++;
        this.partialStep = partialStep;
        this.deltaTime = deltaTime;
    }

    public long frame(){return frame;}
    public float partialStep(){return partialStep;}
    public double deltaTime(){ return deltaTime;}
}
