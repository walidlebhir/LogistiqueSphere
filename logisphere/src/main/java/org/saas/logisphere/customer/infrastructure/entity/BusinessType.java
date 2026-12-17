package org.saas.logisphere.customer.infrastructure.entity;

/**
 * Type d'activité d'une organisation cliente (B2B). Sert à adapter l'accueil et les offres proposées ;
 * les droits sont les mêmes pour tous les types (spec 03 : entreprise, e-commerçant, agent import/export…).
 */
public enum BusinessType {
    /** PME ou grande entreprise qui expédie régulièrement. */
    COMPANY,
    /** Boutique en ligne / e-commerçant. */
    ECOMMERCE,
    /** Agent import / export. */
    IMPORT_EXPORT_AGENT,
    /** Transitaire / commissionnaire de transport. */
    FREIGHT_FORWARDER,
    /** Industriel / distributeur. */
    INDUSTRIAL,
    OTHER
}
