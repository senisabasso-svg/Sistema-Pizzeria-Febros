import connectDatabase.conection;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stress pre-producción Almacenes:
 * 10 vendedores × 200 ventas/caja + productos create/update + arqueo.
 */
public class ProdReadyStressQa {

    private static final Path REPORT = Path.of("qa-reports", "PROD_READY_STRESS.txt");
    private static final int VENDEDORES = 10;
    private static final int VENTAS_POR_CAJA = 200;
    private static final double APERTURA = 1000.0;
    private static final double PRECIO = 100.0;
    private static final double COSTO = 40.0;

    private static final List<String> FAILS = new ArrayList<>();
    private static final List<String> PASSES = new ArrayList<>();
    private static final List<String> WARNS = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Locale.setDefault(new Locale("es", "UY"));
        Class.forName("org.sqlite.JDBC");

        String db = System.getProperty("proyectomago.db.path");
        if (db == null || db.isBlank()) {
            throw new IllegalStateException("Falta -Dproyectomago.db.path");
        }
        Files.createDirectories(REPORT.getParent());

        long t0 = System.currentTimeMillis();
        wipe(db);
        // Forzar schema sobre la DB de stress (property ya seteada por -D).
        try (Connection boot = new conection().getConnection()) {
            // ensureSchema
        }
        // Verificación: conection debe apuntar a la misma DB del test.
        String resolved = conection.resolveDatabasePath();
        if (!new java.io.File(resolved).getAbsolutePath()
                .equalsIgnoreCase(new java.io.File(db).getAbsolutePath())) {
            throw new IllegalStateException("DB mismatch resolved=" + resolved + " expected=" + db);
        }

        seedProductosYVendedores(db);
        check("seed.vendedores", count(db, "SELECT COUNT(*) FROM vendedores") == VENDEDORES,
                "vendedores=" + count(db, "SELECT COUNT(*) FROM vendedores"));
        check("seed.productos", count(db, "SELECT COUNT(*) FROM menuPrecios") >= 3,
                "productos=" + count(db, "SELECT COUNT(*) FROM menuPrecios"));

        Map<Integer, TurnoEsperado> turnos = new LinkedHashMap<>();
        long baseMs = System.currentTimeMillis() - (VENDEDORES + 2L) * 60_000L;

        for (int v = 1; v <= VENDEDORES; v++) {
            String vend = "Vend" + v;
            long openMs = baseMs + v * 60_000L;
            String apertura = fmt(openMs);
            int cajaId = openCaja(db, apertura, APERTURA, vend);

            double efe = 0, tar = 0, trf = 0, costo = 0;
            // 200 ventas: ciclo EFECTIVO / TARJETA / TRANSFERENCIA
            for (int i = 0; i < VENTAS_POR_CAJA; i++) {
                String forma = switch (i % 3) {
                    case 0 -> "EFECTIVO";
                    case 1 -> "TARJETA";
                    default -> "TRANSFERENCIA";
                };
                // timestamp dentro del turno, ordenado
                String fecha = fmt(openMs + 1000L + i * 200L);
                String producto = (i % 2 == 0) ? "Prod QA Base" : "Prod QA Extra";
                double sub = PRECIO; // 1 unidad
                double cTot = COSTO;
                insertVenta(db, fecha, producto, 1, PRECIO, COSTO, sub, cTot, forma);
                if ("EFECTIVO".equals(forma)) {
                    efe += sub;
                } else if ("TARJETA".equals(forma)) {
                    tar += sub;
                } else {
                    trf += sub;
                }
                costo += cTot;
            }

            double esperado = round2(APERTURA + efe); // sin movimientos
            long closeMs = openMs + 1000L + VENTAS_POR_CAJA * 200L + 5000L;
            String cierre = fmt(closeMs);
            closeCaja(db, cajaId, cierre, esperado, esperado, 0);

            TurnoEsperado te = new TurnoEsperado(cajaId, vend, apertura, cierre, efe, tar, trf, costo, esperado);
            turnos.put(cajaId, te);

            // Verificar arqueo leído como lo hace CajaDialog
            double efeDb = sumForma(db, apertura, cierre, "EFECTIVO");
            double tarDb = sumForma(db, apertura, cierre, "TARJETA");
            double trfDb = sumForma(db, apertura, cierre, "TRANSFERENCIA");
            double esperadoDb = round2(APERTURA + efeDb);
            check("caja." + v + ".efe", nearly(efeDb, efe), "efe db=" + efeDb + " exp=" + efe);
            check("caja." + v + ".tar", nearly(tarDb, tar), "tar db=" + tarDb + " exp=" + tar);
            check("caja." + v + ".trf", nearly(trfDb, trf), "trf db=" + trfDb + " exp=" + trf);
            check("caja." + v + ".esperado", nearly(esperadoDb, esperado),
                    "esperado db=" + esperadoDb + " exp=" + esperado);
            check("caja." + v + ".vendedor",
                    vend.equals(queryStr(db, "SELECT vendedor FROM cajas WHERE id=?", cajaId)),
                    "vendedor caja");
            check("caja." + v + ".cerrada",
                    "CERRADA".equalsIgnoreCase(queryStr(db, "SELECT estado FROM cajas WHERE id=?", cajaId)),
                    "estado");
            check("caja." + v + ".ventas.count",
                    count(db, "SELECT COUNT(*) FROM venta_detalle WHERE fecha>=? AND fecha<=?",
                            apertura, cierre) == VENTAS_POR_CAJA,
                    "count ventas turno");
        }

        // Totales globales
        int totalVentas = VENDEDORES * VENTAS_POR_CAJA;
        check("global.ventas", count(db, "SELECT COUNT(*) FROM venta_detalle") == totalVentas,
                "total=" + count(db, "SELECT COUNT(*) FROM venta_detalle") + " exp=" + totalVentas);
        check("global.cajas", count(db, "SELECT COUNT(*) FROM cajas WHERE estado='CERRADA'") == VENDEDORES,
                "cajas cerradas");

        // Productos: crear / modificar / vender por SKU
        upsertProducto(db, "Prod Nuevo QA", 150, 60, "Snacks", "SKU-NEW-QA");
        check("prod.create",
                count(db, "SELECT COUNT(*) FROM menuPrecios WHERE sku='SKU-NEW-QA'") == 1, "sku nuevo");
        updateProducto(db, "SKU-NEW-QA", "Prod Nuevo QA Edit", 175, 70, "Snacks");
        check("prod.update.precio",
                nearly(sum(db, "SELECT precio FROM menuPrecios WHERE sku='SKU-NEW-QA'"), 175),
                "precio editado");
        check("prod.update.nombre",
                "Prod Nuevo QA Edit".equals(queryStr(db, "SELECT nombre FROM menuPrecios WHERE sku=?", "SKU-NEW-QA")),
                "nombre editado");

        // Venta post-modificación en nueva caja
        String vendExtra = "Vend1";
        String ap2 = fmt(System.currentTimeMillis());
        int cajaExtra = openCaja(db, ap2, 500, vendExtra);
        insertVenta(db, fmt(System.currentTimeMillis() + 1000), "Prod Nuevo QA Edit",
                2, 175, 70, 350, 140, "TRANSFERENCIA");
        double efe2 = sumForma(db, ap2, null, "EFECTIVO");
        double trf2 = sumForma(db, ap2, null, "TRANSFERENCIA");
        double esp2 = round2(500 + efe2);
        closeCaja(db, cajaExtra, fmt(System.currentTimeMillis() + 2000), esp2, esp2, 0);
        check("prod.sell.after.edit", nearly(trf2, 350), "transf post-edit=" + trf2);
        check("prod.sell.no.efe", nearly(efe2, 0), "efe post-edit=" + efe2);

        // Informes por caja/vendedor: cada VendN debe sumar su turno
        for (TurnoEsperado te : turnos.values()) {
            double ventasInf = sum(db,
                    "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha>=? AND fecha<=?",
                    te.apertura, te.cierre);
            check("informe.caja." + te.cajaId + ".total",
                    nearly(ventasInf, te.efe + te.tar + te.trf),
                    "ventas=" + ventasInf);
            String vendDb = queryStr(db, "SELECT vendedor FROM cajas WHERE id=?", te.cajaId);
            check("informe.caja." + te.cajaId + ".vend", te.vendedor.equals(vendDb), vendDb);
        }

        // Regresión: cobro sin caja abierta (debe bloquearse en prod)
        boolean permiteSinCaja = true; // se valida contra código fuente / comportamiento
        try {
            // Simula condición: todas cerradas
            int abiertas = count(db, "SELECT COUNT(*) FROM cajas WHERE estado='ABIERTA'");
            check("estado.sin.caja.abierta", abiertas == 0, "abiertas=" + abiertas);
            // Marcamos WARN si el código de app aún permite cobrar sin caja
            String src = Files.readString(Path.of("src/proyectomago/panelclass/PrincipalPanel.java"),
                    StandardCharsets.UTF_8);
            boolean bloquea = src.contains("No hay caja abierta")
                    || src.contains("caja abierta") && src.contains("registrarVenta")
                            && src.contains("ABIERTA");
            // Heurística más precisa: buscar guard antes de registrar
            boolean hasGuard = src.contains("count(*) FROM cajas WHERE estado = 'ABIERTA'")
                    || src.contains("estado='ABIERTA'")
                    || src.contains("estado = 'ABIERTA'");
            if (!hasGuard) {
                fail("prod.block.cobro.sin.caja",
                        "PrincipalPanel permite cobrar sin validar caja ABIERTA (B6)");
                permiteSinCaja = true;
            } else {
                pass("prod.block.cobro.sin.caja", "hay guard de caja abierta");
                permiteSinCaja = false;
            }

            boolean hasDebounce = src.contains("cobrando") || src.contains("procesandoCobro");
            if (!hasDebounce) {
                fail("prod.block.doble.cobro",
                        "procesarOrden sin debounce/flag anti doble click (B7)");
            } else {
                pass("prod.block.doble.cobro", "hay flag anti reentrada");
            }

            boolean hasTransfer = src.contains("\"Transferencia\"") && src.contains("TRANSFERENCIA");
            check("prod.pago.transferencia", hasTransfer, "opción Transferencia en cobro");

            boolean stockPin = src.contains("abrirStock") && src.contains("AdminPin.pedir");
            check("prod.stock.pin", stockPin, "PIN en stock");

            String inf = Files.readString(Path.of("src/proyectomago/panelclass/InformesDialog.java"),
                    StandardCharsets.UTF_8);
            check("prod.informes.por.caja",
                    inf.contains("CajaResumen") || inf.contains("Detalle por caja"),
                    "informes agrupados por caja");
            check("prod.informes.vendedor",
                    inf.contains("vendedor"),
                    "muestra vendedor");
        } catch (Exception e) {
            fail("prod.source.scan", e.getMessage());
        }

        long ms = System.currentTimeMillis() - t0;
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(REPORT, StandardCharsets.UTF_8))) {
            w.println("PROD READY STRESS — Almacenes");
            w.println("DB: " + db);
            w.println("Vendors: " + VENDEDORES + " · Ventas/caja: " + VENTAS_POR_CAJA
                    + " · Total ventas: " + totalVentas);
            w.println("Elapsed ms: " + ms);
            w.println();
            w.println("PASS=" + PASSES.size() + " FAIL=" + FAILS.size() + " WARN=" + WARNS.size());
            w.println();
            for (String s : PASSES) {
                w.println("PASS  " + s);
            }
            for (String s : WARNS) {
                w.println("WARN  " + s);
            }
            for (String s : FAILS) {
                w.println("FAIL  " + s);
            }
            w.println();
            w.println("VEREDICTO: " + (FAILS.isEmpty() ? "OK_PARA_PRODUCCION_DATOS" : "NO_LISTO"));
            if (!FAILS.isEmpty()) {
                w.println("NO LISTO PARA PRODUCCIÓN hasta resolver FAIL.");
            } else {
                w.println("Stress de datos/caja OK. Revisar WARN si hay.");
            }
            w.println("permiteSinCajaCodigo=" + permiteSinCaja);
        }

        System.out.println("REPORT " + REPORT.toAbsolutePath());
        System.out.println("PASS=" + PASSES.size() + " FAIL=" + FAILS.size());
        for (String f : FAILS) {
            System.out.println("FAIL " + f);
        }
        if (!FAILS.isEmpty()) {
            System.exit(2);
        }
    }

    private static void wipe(String db) throws Exception {
        Files.deleteIfExists(Path.of(db));
    }

    private static void seedProductosYVendedores(String db) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db)) {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO menuPrecios (nombre, precio, costo, tipo, sku) VALUES (?,?,?,?,?)")) {
                ps.setString(1, "Prod QA Base");
                ps.setDouble(2, PRECIO);
                ps.setDouble(3, COSTO);
                ps.setString(4, "General");
                ps.setString(5, "SKU-BASE");
                ps.executeUpdate();
                ps.setString(1, "Prod QA Extra");
                ps.setDouble(2, PRECIO);
                ps.setDouble(3, COSTO);
                ps.setString(4, "General");
                ps.setString(5, "SKU-EXTRA");
                ps.executeUpdate();
                ps.setString(1, "Prod QA Bebida");
                ps.setDouble(2, 80);
                ps.setDouble(3, 30);
                ps.setString(4, "Bebidas");
                ps.setString(5, "SKU-BEB");
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO stock (nombre, cantidad, unidad, costo_unitario, minimo, categoria) VALUES (?,?,?,?,?,?)")) {
                for (String n : List.of("Prod QA Base", "Prod QA Extra", "Prod QA Bebida")) {
                    ps.setString(1, n);
                    ps.setDouble(2, 50000);
                    ps.setString(3, "u");
                    ps.setDouble(4, COSTO);
                    ps.setDouble(5, 1);
                    ps.setString(6, "General");
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO vendedores (nombre) VALUES (?)")) {
                for (int i = 1; i <= VENDEDORES; i++) {
                    ps.setString(1, "Vend" + i);
                    ps.executeUpdate();
                }
            }
        }
    }

    private static int openCaja(String db, String apertura, double monto, String vendedor) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO cajas (fecha_apertura, monto_apertura, estado, vendedor) VALUES (?,?, 'ABIERTA', ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, apertura);
            ps.setDouble(2, monto);
            ps.setString(3, vendedor);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new IllegalStateException("No se obtuvo id de caja");
                }
                return keys.getInt(1);
            }
        }
    }

    private static void closeCaja(String db, int id, String cierre, double esperado, double contado, double dif)
            throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE cajas SET fecha_cierre=?, monto_esperado=?, monto_contado=?, diferencia=?, estado='CERRADA' WHERE id=?")) {
            ps.setString(1, cierre);
            ps.setDouble(2, esperado);
            ps.setDouble(3, contado);
            ps.setDouble(4, dif);
            ps.setInt(5, id);
            ps.executeUpdate();
        }
    }

    private static void insertVenta(String db, String fecha, String producto, int cant,
                                    double precio, double costo, double sub, double cTot, String forma)
            throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO venta_detalle (fecha, producto, tipo, cantidad, precio_unit, costo_unit, subtotal, costo_total, forma_pago) "
                             + "VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, fecha);
            ps.setString(2, producto);
            ps.setString(3, "General");
            ps.setInt(4, cant);
            ps.setDouble(5, precio);
            ps.setDouble(6, costo);
            ps.setDouble(7, sub);
            ps.setDouble(8, cTot);
            ps.setString(9, forma);
            ps.executeUpdate();
        }
        // descontar stock como la app
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE stock SET cantidad = MAX(cantidad - ?, 0) "
                             + "WHERE id = (SELECT id FROM stock WHERE lower(nombre)=lower(?) ORDER BY id LIMIT 1)")) {
            ps.setInt(1, cant);
            ps.setString(2, producto);
            ps.executeUpdate();
        }
    }

    private static void upsertProducto(String db, String nombre, double precio, double costo, String tipo, String sku)
            throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO menuPrecios (nombre, precio, costo, tipo, sku) VALUES (?,?,?,?,?)")) {
            ps.setString(1, nombre);
            ps.setDouble(2, precio);
            ps.setDouble(3, costo);
            ps.setString(4, tipo);
            ps.setString(5, sku);
            ps.executeUpdate();
        }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO stock (nombre, cantidad, unidad, costo_unitario, minimo, categoria) VALUES (?,?,?,?,?,?)")) {
            ps.setString(1, nombre);
            ps.setDouble(2, 1000);
            ps.setString(3, "u");
            ps.setDouble(4, costo);
            ps.setDouble(5, 1);
            ps.setString(6, tipo);
            ps.executeUpdate();
        }
    }

    private static void updateProducto(String db, String sku, String nombre, double precio, double costo, String tipo)
            throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE menuPrecios SET nombre=?, precio=?, costo=?, tipo=? WHERE sku=?")) {
            ps.setString(1, nombre);
            ps.setDouble(2, precio);
            ps.setDouble(3, costo);
            ps.setString(4, tipo);
            ps.setString(5, sku);
            ps.executeUpdate();
        }
    }

    private static double sumForma(String db, String desde, String hasta, String forma) throws Exception {
        if ("EFECTIVO".equals(forma)) {
            if (hasta == null) {
                return sum(db, "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha>=? "
                        + "AND (forma_pago IS NULL OR trim(forma_pago)='' OR upper(forma_pago)='EFECTIVO')", desde);
            }
            return sum(db, "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha>=? AND fecha<=? "
                    + "AND (forma_pago IS NULL OR trim(forma_pago)='' OR upper(forma_pago)='EFECTIVO')", desde, hasta);
        }
        if (hasta == null) {
            return sum(db, "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha>=? AND upper(forma_pago)=?",
                    desde, forma);
        }
        return sum(db, "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha>=? AND fecha<=? AND upper(forma_pago)=?",
                desde, hasta, forma);
    }

    private static int count(String db, String sql, Object... args) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static double sum(String db, String sql, Object... args) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    private static String queryStr(String db, String sql, Object... args) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static void bind(PreparedStatement ps, Object... args) throws Exception {
        for (int i = 0; i < args.length; i++) {
            ps.setObject(i + 1, args[i]);
        }
    }

    private static String fmt(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(ms));
    }

    private static double round2(double n) {
        return Math.round(n * 100.0) / 100.0;
    }

    private static boolean nearly(double a, double b) {
        return Math.abs(a - b) < 0.009;
    }

    private static void check(String id, boolean ok, String evidence) {
        if (ok) {
            pass(id, evidence);
        } else {
            fail(id, evidence);
        }
    }

    private static void pass(String id, String evidence) {
        PASSES.add(id + " | " + evidence);
        System.out.println("PASS " + id + " | " + evidence);
    }

    private static void fail(String id, String evidence) {
        FAILS.add(id + " | " + evidence);
        System.out.println("FAIL " + id + " | " + evidence);
    }

    private static final class TurnoEsperado {
        final int cajaId;
        final String vendedor;
        final String apertura;
        final String cierre;
        final double efe, tar, trf, costo, esperado;

        TurnoEsperado(int cajaId, String vendedor, String apertura, String cierre,
                      double efe, double tar, double trf, double costo, double esperado) {
            this.cajaId = cajaId;
            this.vendedor = vendedor;
            this.apertura = apertura;
            this.cierre = cierre;
            this.efe = efe;
            this.tar = tar;
            this.trf = trf;
            this.costo = costo;
            this.esperado = esperado;
        }
    }
}
