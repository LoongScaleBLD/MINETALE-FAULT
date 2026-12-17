package cn.jehorstudio.minetale.kernel.engine.play;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

public final class Play implements AutoCloseable{
    private final ZipFile archive;
    private final Path directory;

    private final Metadata metadata;
    public Metadata metadata() {return metadata;}

    private final String scene;
    public String scene(){return scene;}

    private final Map<String, String> actors;
    public Map<String,String> actors(){return actors;}

    private final Map<String, String> libraries;
    public Map<String,String> libraries(){return libraries;}

    private Play(
            ZipFile archive,
            Path directory,
            Metadata metadata,
            String scene,
            Map<String, String> actors,
            Map<String, String> libraries
    ){
        this.archive=archive;
        this.directory=directory;
        this.metadata=metadata;
        this.scene=scene;
        this.actors=Map.copyOf(actors);
        this.libraries=Map.copyOf(libraries);
    }

    public static Play load(Path path) throws IOException{
        if (Files.isDirectory(path)){
            return load(null, path.toRealPath());
        }

        var archive = new ZipFile(
                path.toFile(),
                StandardCharsets.UTF_8
        );

        try {
            return load(archive, null);
        } catch (IOException | RuntimeException error){
            try {
                archive.close();
            } catch (IOException closeError){
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    private static Play load(ZipFile archive, Path directory) throws IOException{
        Set<String> paths = listEntries(archive, directory);

        Metadata metadata= Metadata.parse(readText(
                archive, directory, "metadata.json"
        ));

        String scene = readText(archive, directory, "scene.act");

        Map<String, String> actors=new HashMap<>();

        Map<String, String> libraries=new HashMap<>();
        for (String name: paths){
            if (name.startsWith("libs/") && name.endsWith(".act")){
                String id=name.substring(name.lastIndexOf('/')+1, name.length()-4);
                if (id.isEmpty() || libraries.putIfAbsent(id,readText(archive,directory,name))!=null){
                    throw new IOException("空或重复的库名: "+name);
                }
            }
            if (name.startsWith("actors/")&& name.endsWith(".act")){
                String id = name.substring(
                        "actors/".length(),
                        name.length() - ".act".length()
                );

                if (id.isEmpty()
                        || id.contains("/")
                        || id.contains("\\")
                        || id.equalsIgnoreCase("scene")
                ){
                    throw new IOException(
                            "非法的Actor ID: "+id
                    );
                }

                actors.put(id, readText(archive, directory, name));
            }
        }

        return new Play(archive, directory, metadata, scene, actors, libraries);
    }

    /** 获取Play内所有文件的相对路径 */
    private static Set<String> listEntries(
            ZipFile archive, Path directory
    ) throws IOException{
        Set<String> paths = new HashSet<>();

        if (archive!=null){
            var entries = archive.entries();

            while (entries.hasMoreElements()){
                var entry = entries.nextElement();
                String name = entry.getName();

                if (!paths.add(name)){
                    throw new IOException("重复条目: "+name);
                }
            }

            paths.removeIf(name -> name.endsWith("/"));
        } else {
            try(var stream = Files.walk(directory)){
                var iterator = stream.iterator();

                while (iterator.hasNext()){
                    var path = iterator.next();

                    if (!Files.isRegularFile(path)) continue;

                    paths.add(directory.relativize(path)
                            .toString()
                            .replace(File.separatorChar, '/')
                    );
                }
            }
        }

        return paths;
    }

    /** 读取Play内含的资源，路径相对于assets目录 */
    public InputStream openAsset(String path) throws IOException{
        for(String part: path.split("/", -1)){
            if (part.isEmpty()
                    || part.equals(".")
                    || part.equals("..")
                    || part.contains("\\")
                    || part.contains(":")
            ){
                throw new IOException("非法资源路径: "+path);
            }
        }
        return openEntry(archive, directory, "assets/"+path);
    }

    private static InputStream openEntry(
            ZipFile archive, Path directory, String path
    ) throws IOException{
        if (archive!=null){
            var entry = archive.getEntry(path);
            if (entry==null || entry.isDirectory()){
                throw new FileNotFoundException(path);
            }

            return archive.getInputStream(entry);
        }

        Path file = directory.resolve(path).toRealPath();

        if (!file.startsWith(directory)){
            throw new IOException("非法资源路径: "+path);
        }

        if (!Files.isRegularFile(file)){
            throw new FileNotFoundException(path);
        }

        return Files.newInputStream(file);
    }

    private static String readText(
            ZipFile archive, Path directory, String path
    ) throws IOException{
        try(var stream = openEntry(archive, directory, path)) {
            return new String(
                    stream.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }

    @Override
    public void close() throws IOException{
        if (archive!=null){
            archive.close();
        }
    }
}