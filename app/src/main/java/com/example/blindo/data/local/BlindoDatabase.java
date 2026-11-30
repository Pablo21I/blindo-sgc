package com.example.blindo.data.local;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.example.blindo.data.local.dao.EppDao;
import com.example.blindo.data.local.dao.ReglaTrabajoEppDao;
import com.example.blindo.data.local.dao.TrabajoDao;
import com.example.blindo.data.local.dao.ZonaDao;

import com.example.blindo.data.local.entity.EppEntity;
import com.example.blindo.data.local.entity.ReglaTrabajoEppEntity;
import com.example.blindo.data.local.entity.TrabajoEntity;
import com.example.blindo.data.local.entity.ZonaEntity;

/**
 * Base de datos local Room (SQLite) que guarda únicamente los catálogos normativos
 * de referencia (trabajos, EPP base, reglas y zonas).
 * Toda la información operativa se sincroniza con el servidor Laravel + MySQL.
 */
@Database(
    entities = {
        TrabajoEntity.class,
        EppEntity.class,
        ReglaTrabajoEppEntity.class,
        ZonaEntity.class
    },
    version = 4,
    exportSchema = false
)
public abstract class BlindoDatabase extends RoomDatabase {

    public abstract TrabajoDao trabajoDao();
    public abstract EppDao eppDao();
    public abstract ReglaTrabajoEppDao reglaTrabajoEppDao();
    public abstract ZonaDao zonaDao();

    private static volatile BlindoDatabase INSTANCE;

    /** Devuelve una única instancia compartida de la base local (patrón Singleton). */
    public static BlindoDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (BlindoDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                        context.getApplicationContext(),
                        BlindoDatabase.class,
                        "blindo_database.db"
                    )
                    .fallbackToDestructiveMigration()
                    .build();
                }
            }
        }
        return INSTANCE;
    }
}
