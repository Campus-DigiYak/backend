package com.digiyak.campus.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "campuses", schema = "campus")
public class Campus {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "center_lat", nullable = false)
    private double centerLat;

    @Column(name = "center_lng", nullable = false)
    private double centerLng;

    @Column(name = "platform_cut_bps", nullable = false)
    private int platformCutBps;

    @Column(name = "runner_cash_credit_limit_pesewas", nullable = false)
    private int runnerCashCreditLimitPesewas;

    @Column(nullable = false)
    private boolean active;

    protected Campus() {
    }

    public Campus(
            String code,
            String name,
            double centerLat,
            double centerLng,
            int platformCutBps,
            int runnerCashCreditLimitPesewas
    ) {
        this.id = UUID.randomUUID();
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.currency = "GHS";
        this.centerLat = centerLat;
        this.centerLng = centerLng;
        this.platformCutBps = platformCutBps;
        this.runnerCashCreditLimitPesewas = runnerCashCreditLimitPesewas;
        this.active = true;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCurrency() { return currency; }
    public double getCenterLat() { return centerLat; }
    public double getCenterLng() { return centerLng; }
    public int getPlatformCutBps() { return platformCutBps; }
    public int getRunnerCashCreditLimitPesewas() { return runnerCashCreditLimitPesewas; }
    public boolean isActive() { return active; }
}
