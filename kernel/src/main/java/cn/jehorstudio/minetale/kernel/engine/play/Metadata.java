package cn.jehorstudio.minetale.kernel.engine.play;

import com.badlogic.gdx.utils.JsonReader;

import java.util.List;

public record Metadata(
        int formatVersion,
        String version,
        String name,
        List<String> authors,
        String description
) {
    public static Metadata parse(String source){
        var json = new JsonReader().parse(source);
        var authors = json.get("authors");

        return new Metadata(
                json.getInt("formatVersion"),
                json.getString("version"),
                json.getString("name"),
                authors == null
                        ? List.of()
                        : List.of(authors.asStringArray()),
                json.getString("description", "")
        );
    }
}
