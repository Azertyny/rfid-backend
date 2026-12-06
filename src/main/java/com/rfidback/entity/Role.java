package com.rfidback.entity;

public enum Role {
    ADMINISTRATEUR,
    // « Chef d'équipe » (spec 019): the Opérateur's rights plus pickers, work hours, activities, tags and packets;
    // never users, readers, scan settings or anomalies.
    CHEF_EQUIPE,
    OPERATEUR;

    public String authority() {
        return "ROLE_" + name();
    }
}
