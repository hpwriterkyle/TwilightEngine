package cn.krforge;
import com.github.ginirohikocha.reforge.ChaReforge;
import com.google.gson.Gson;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
/** Durable pre-commit snapshots for manual diagnosis; never automatically reissues items. */
public final class OperationLog {
 private static final Gson JSON=new Gson();private OperationLog(){}
 public static void record(ChaReforge plugin,Player player,String kind,ItemStack before,ItemStack result){if(!plugin.runtimeConfig().getBoolean("forge.operation-log",true))return;try{Path folder=plugin.getDataFolder().toPath().resolve("operations");Files.createDirectories(folder);var record=new LinkedHashMap<String,Object>();record.put("id",UUID.randomUUID().toString());record.put("time",Instant.now().toString());record.put("player",player.getUniqueId().toString());record.put("kind",kind);record.put("phase","prepared");record.put("before",encode(before));record.put("result",encode(result));byte[] bytes=(JSON.toJson(record)+"\n").getBytes(StandardCharsets.UTF_8);try(var file=FileChannel.open(folder.resolve(LocalDate.now()+".jsonl"),StandardOpenOption.CREATE,StandardOpenOption.WRITE,StandardOpenOption.APPEND)){ByteBuffer b=ByteBuffer.wrap(bytes);while(b.hasRemaining())file.write(b);file.force(true);}}catch(Exception ex){throw new IllegalStateException("操作备份写入失败，操作已取消",ex);}}
 private static String encode(ItemStack i){return ForgeService.empty(i)?"":Base64.getEncoder().encodeToString(i.serializeAsBytes());}
}
