package com.example.blindo.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.blindo.data.local.entity.EppEntity
import com.example.blindo.data.local.entity.ReglaTrabajoEppEntity
import com.example.blindo.data.local.entity.TrabajoEntity
import com.example.blindo.data.local.entity.ZonaEntity

/**
 * Consultas locales (DAOs de Room) para los catálogos estáticos de normas STPS.
 */

/** Acceso local al catálogo de trabajos de alto riesgo. */
@Dao
interface TrabajoDao {
    @Query("SELECT * FROM trabajos ORDER BY id DESC")
    fun getAllTrabajos(): List<TrabajoEntity>

    @Query("SELECT * FROM trabajos WHERE id = :id LIMIT 1")
    fun getTrabajoById(id: Int): TrabajoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertTrabajo(trabajo: TrabajoEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(list: List<TrabajoEntity>)
}

/** Acceso local al catálogo base de EPP (NOM-017-STPS). */
@Dao
interface EppDao {
    @Query("SELECT * FROM epp ORDER BY nombre ASC")
    fun getAllEpps(): List<EppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(list: List<EppEntity>)
}

/** Acceso local a las reglas que indican qué EPP exige cada trabajo. */
@Dao
interface ReglaTrabajoEppDao {
    @Query("SELECT * FROM reglas_trabajo_epp WHERE trabajoId = :trabajoId")
    fun getReglasPorTrabajo(trabajoId: Int): List<ReglaTrabajoEppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRegla(regla: ReglaTrabajoEppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(list: List<ReglaTrabajoEppEntity>)
}

/** Acceso local al catálogo de zonas de la planta. */
@Dao
interface ZonaDao {
    @Query("SELECT * FROM zonas ORDER BY id ASC")
    fun getAllZonas(): List<ZonaEntity>

    @Query("SELECT * FROM zonas WHERE LOWER(nombre) = LOWER(:nombre) LIMIT 1")
    fun findByNombre(nombre: String): ZonaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertZona(zona: ZonaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(list: List<ZonaEntity>)
}
