package cn.jehorstudio.minetale.kernel.engine.actor.collision;

import cn.jehorstudio.minetale.kernel.lib.resource.Model;

import java.util.*;

/**在ACT编译期收集碰撞关系，预加载对应的模型资源*/
public record CollisionCompile(
        Set<Relation> relations,
        Set<Model.Geckolib> models
) {
    public record Relation(String source, String target){}

    public CollisionCompile{
        relations = Set.copyOf(relations);
        models = Set.copyOf(models);
    }

    public static CollisionCompile empty(){
        return new CollisionCompile(Set.of(), Set.of());
    }

    public Set<String> participatingTypes(){
        Set<String> ids=new HashSet<>();

        for (var r:relations){
            ids.add(r.source());
            ids.add(r.target());
        }

        return ids;
    }

    public static String literal(String code){
        if (code.length() < 2
                || !code.startsWith("\"")
                || !code.endsWith("\"")) {
            throw new IllegalArgumentException(
                    "应该提供Actor的ID字符串字面量: " + code
            );
        }

        return code.substring(1, code.length()-1).translateEscapes();
    }

    public static final class Builder{

        private final Set<Relation> relations = new HashSet<>();

        private final Map<String, Set<String>> models =
                new HashMap<>();

        private final Set<String> dynamic = new HashSet<>();

        public void query(String owner, List<String> args) {
            String target = literal(args.getLast());

            String source = args.size() == 1
                    ? Objects.requireNonNull(owner)
                    : literal(args.getFirst());

            relations.add(new Relation(source, target));
        }

        public void model(String owner, String code) {
            if (owner == null) return;

            if (!code.matches("\"(?:[^\"\\\\]|\\\\.)*\"")) {
                dynamic.add(owner);
                return;
            }

            models.computeIfAbsent(owner, k -> new HashSet<>())
                    .add(literal(code));
        }

        public CollisionCompile build(Set<String> actorIds) {
            var participating = new CollisionCompile(
                    relations, Set.of()
            ).participatingTypes();

            Set<Model.Geckolib> used =
                    EnumSet.noneOf(Model.Geckolib.class);

            for (String id : participating) {
                if (!actorIds.contains(id)) {
                    throw new IllegalArgumentException(
                            "未知Actor: " + id
                    );
                }

                for (String model : models.getOrDefault(id, Set.of())) {
                    used.add(Model.Geckolib.valueOf(model));
                }

                if (dynamic.contains(id)) {
                    used.addAll(Arrays.asList(Model.Geckolib.values()));
                }
            }

            return new CollisionCompile(relations, used);
        }

        //TODO: 暂时放在这里，但实际上这部分并不完全属于collision，只是这里有已经实现过的收集设施，未来一起搬走。
        public Set<Model.Geckolib> renderModels() {

            var used = EnumSet.noneOf(Model.Geckolib.class);

            for (var names : models.values()) {
                for (String name : names) {
                    used.add(Model.Geckolib.valueOf(name));
                }
            }

            if (!dynamic.isEmpty()) {
                used.addAll(
                        Arrays.asList(Model.Geckolib.values())
                );
            }

            return Set.copyOf(used);
        }
    }
}
