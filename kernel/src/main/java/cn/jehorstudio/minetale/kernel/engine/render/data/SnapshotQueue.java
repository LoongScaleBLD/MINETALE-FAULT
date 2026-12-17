package cn.jehorstudio.minetale.kernel.engine.render.data;

public final class SnapshotQueue {
    public record Pair(RenderSnapshot previous, RenderSnapshot current){
        public float alpha(long now){
            if (previous==null) return 1f;
            long interval=current.timestamp()-previous.timestamp();
            if (interval<=0) return 1f;
            return (float)Math.clamp((now-current.timestamp())/(double)interval, 0.0, 1.0);
        }
    }

    private Pair latest=new Pair(null,null);

    public synchronized void publish(RenderSnapshot snapshot){
        latest=new Pair(latest.current(), snapshot);
    }

    public synchronized Pair latest(){return latest;}
}
