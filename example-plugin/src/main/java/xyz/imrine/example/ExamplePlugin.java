package xyz.imrine.example;

import com.google.gson.Gson;
import fr.ibrakash.helper.paper.chunk.ChunkConsumer;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExamplePlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        Gson gson = new Gson();
        String payload = gson.toJson(new Status("enabled", getDescription().getVersion()));
        getLogger().info("Runtime library loaded correctly: " + payload);

        System.out.println(ChunkConsumer.class.getName());
    }

    private record Status(String state, String version) {
    }
}

