package com.example.blindo.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entidades locales (Room) usadas únicamente para los catálogos normativos STPS
 * que no cambian por sesión: trabajos de riesgo, catálogo base de EPP, reglas y zonas.
 * Los datos operativos (usuarios, personal, entregas de EPP y validaciones) viven en MySQL vía Laravel.
 */

/** Catálogo de tareas de riesgo industrial con su norma STPS y categoría SIMOPS. */
@Entity(tableName = "trabajos")
data class TrabajoEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String,
    val norma: String,
    val riesgo: String,
    val categoriaRiesgo: String = "GENERAL"
)

/** Catálogo base de Equipos de Protección Personal (EPP) y su vida útil estándar en meses. */
@Entity(tableName = "epp")
data class EppEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String,
    val vidaUtilMeses: Int = 12
)

/** Relación entre cada trabajo y los EPP obligatorios o recomendados que exige. */
@Entity(tableName = "reglas_trabajo_epp")
data class ReglaTrabajoEppEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val trabajoId: Int,
    val eppId: Int,
    val esObligatorio: Boolean
)

/** Zonas físicas de la planta disponibles al validar un trabajo. */
@Entity(tableName = "zonas")
data class ZonaEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String
)
