import connectDatabase.conection;
import java.io.File;
import java.sql.Connection;
import java.sql.Statement;

/** Crea/limpia prueba.db dejando solo el schema vacío. */
public final class MakeCleanDb {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Uso: MakeCleanDb <ruta-prueba.db>");
            System.exit(2);
        }
        File db = new File(args[0]).getAbsoluteFile();
        db.getParentFile().mkdirs();
        if (db.exists() && !db.delete()) {
            throw new IllegalStateException("No se pudo borrar: " + db);
        }
        System.setProperty("proyectomago.db.path", db.getAbsolutePath());
        conection.resetSchemaFlagForTests();
        try (Connection cn = new conection().getConnection();
             Statement st = cn.createStatement()) {
            // Schema ya creado por conection; vaciar por si acaso.
            String[] tables = {
                "venta_detalle", "informes", "movimientos_caja", "cajas",
                "menuPrecios", "stock", "clientes"
            };
            for (String t : tables) {
                try {
                    st.executeUpdate("DELETE FROM " + t);
                } catch (Exception ignored) {
                    // tabla puede no existir en variantes
                }
            }
            try {
                st.executeUpdate("DELETE FROM sqlite_sequence");
            } catch (Exception ignored) {
            }
        }
        System.out.println("OK clean db: " + db.getAbsolutePath() + " (" + db.length() + " bytes)");
    }
}
