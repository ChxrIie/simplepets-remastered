package dev.actiongenius.simplepets.model;

import java.util.UUID;

public class PetData {
    private final UUID uuid;
    private final String petId;
    private final long obtainedAt;
    private double totalEarnings;
  public PetData(UUID uuid, String petId, long obtainedAt, double totalEarnings) {
        this.uuid = uuid;
        this.petId = petId;
        this.obtainedAt = obtainedAt;
        this.totalEarnings = totalEarnings;
    }
  public UUID getUuid() { return uuid; }
    public String getPetId() { return petId; }
    public long getObtainedAt() { return obtainedAt; }
    public double getTotalEarnings() { return totalEarnings; }
    public void addEarnings(double amount) { this.totalEarnings += amount; }
}