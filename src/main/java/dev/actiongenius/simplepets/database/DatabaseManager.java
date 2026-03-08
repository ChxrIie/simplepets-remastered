package dev.actiongenius.simplepets.database;

import dev.actiongenius.simplepets.SimplePets;
import dev.actiongenius.simplepets.model.PetData;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.Bukkit;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class DatabaseManager {
  private final SimplePets plugin;
    private HikariDataSource dataSource;
    private final Map<String, Integer> globalCountCache = new ConcurrentHashMap<>();
  public DatabaseManager(SimplePets plugin) {
        this.plugin = plugin;
        setupPool();
        createTables();
        startCacheTask();
    }
  private void setupPool() {
        HikariConfig config = new HikariConfig();
        String type = plugin.getConfig().getString("database.type", "SQLITE");
        
        if (type.equalsIgnoreCase("MYSQL")) {
            config.setJdbcUrl("jdbc:mysql://" + 
                plugin.getConfig().getString("database.host") + ":" + 
                plugin.getConfig().getInt("database.port") + "/" + 
                plugin.getConfig().getString("database.database"));
            config.setUsername(plugin.getConfig().getString("database.username"));
            config.setPassword(plugin.getConfig().getString("database.password"));
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        } else {
            config.setJdbcUrl("jdbc:sqlite:" + new File(plugin.getDataFolder(), "database.db").getAbsolutePath());
        }
        
        config.setMaximumPoolSize(plugin.getConfig().getInt("database.pool-size", 10));
        dataSource = new HikariDataSource(config);
    }
  private void createTables() {
        try (Connection conn = dataSource.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                "CREATE TABLE IF NOT EXISTS player_pets (" +
                "uuid VARCHAR(36) PRIMARY KEY, " +
                "owner_uuid VARCHAR(36) NOT NULL, " +
                "pet_id VARCHAR(64) NOT NULL, " +
                "obtained_at BIGINT NOT NULL, " +
                "earnings DOUBLE DEFAULT 0)"
            )) {
                ps.execute();
            }
            
            try (PreparedStatement ps = conn.prepareStatement(
                "CREATE TABLE IF NOT EXISTS active_pets (" +
                "owner_uuid VARCHAR(36) NOT NULL, " +
                "slot_index INT NOT NULL, " +
                "pet_uuid VARCHAR(36) NOT NULL, " +
                "PRIMARY KEY (owner_uuid, slot_index))"
            )) {
                ps.execute();
            }
            
            try (PreparedStatement ps = conn.prepareStatement(
                "CREATE INDEX IF NOT EXISTS idx_pet_id ON player_pets(pet_id)"
            )) {
                ps.execute();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
  public CompletableFuture<List<PetData>> loadPets(UUID owner) {
        return CompletableFuture.supplyAsync(() -> {
            List<PetData> pets = new ArrayList<>();
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT * FROM player_pets WHERE owner_uuid = ?")) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        pets.add(new PetData(
                            UUID.fromString(rs.getString("uuid")),
                            rs.getString("pet_id"),
                            rs.getLong("obtained_at"),
                            rs.getDouble("earnings")
                        ));
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
            return pets;
        });
    }
  public CompletableFuture<Map<Integer, UUID>> loadActiveSlots(UUID owner) {
        return CompletableFuture.supplyAsync(() -> {
            Map<Integer, UUID> map = new HashMap<>();
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT slot_index, pet_uuid FROM active_pets WHERE owner_uuid = ?")) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getInt("slot_index"), UUID.fromString(rs.getString("pet_uuid")));
                    }
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
            return map;
        });
    }
  public void savePetAsync(UUID owner, PetData pet) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                     "REPLACE INTO player_pets (uuid, owner_uuid, pet_id, obtained_at, earnings) VALUES (?, ?, ?, ?, ?)")) {
                ps.setString(1, pet.getUuid().toString());
                ps.setString(2, owner.toString());
                ps.setString(3, pet.getPetId());
                ps.setLong(4, pet.getObtainedAt());
                ps.setDouble(5, pet.getTotalEarnings());
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        });
    }
  public void updateActiveSlotsAsync(UUID owner, Map<Integer, UUID> activeSlots) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM active_pets WHERE owner_uuid = ?")) {
                    del.setString(1, owner.toString());
                    del.executeUpdate();
                }
                
                try (PreparedStatement ins = conn.prepareStatement("INSERT INTO active_pets (owner_uuid, slot_index, pet_uuid) VALUES (?, ?, ?)")) {
                    for (Map.Entry<Integer, UUID> entry : activeSlots.entrySet()) {
                        ins.setString(1, owner.toString());
                        ins.setInt(2, entry.getKey());
                        ins.setString(3, entry.getValue().toString());
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
                conn.commit();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        });
    }
  public void deletePetAsync(UUID petUuid) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM player_pets WHERE uuid = ?")) {
                ps.setString(1, petUuid.toString());
                ps.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        });
    }
  private void startCacheTask() {
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement ps = conn.prepareStatement("SELECT pet_id, COUNT(*) as c FROM player_pets GROUP BY pet_id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    globalCountCache.put(rs.getString("pet_id"), rs.getInt("c"));
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }, 0L, 1200L);
    }
  public int getGlobalCount(String petId) {
        return globalCountCache.getOrDefault(petId, 0);
    }
  public void shutdown() {
        if (dataSource != null) dataSource.close();
    }
}