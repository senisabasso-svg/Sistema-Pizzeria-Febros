package proyectomago.panelclass;

import connectDatabase.conection;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Stress QA pizzería: 20 cajas × ~25 ventas + 10 tickets repartidor.
 * Verifica arqueo efectivo/tarjeta e informes vs venta_detalle.
 *
 * Uso:
 *   java -Dproyectomago.db.path=qa-reports/stress.db -cp ... CajaInformesStressQa
 */
public final class CajaInformesStressQa {

    private static final int CAJAS = 20;
    private static final int VENTAS_MIN = 20;
    private static final int VENTAS_MAX = 30;
    private static final int TICKETS_REPARTIDOR = 10;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] PRODUCTOS = {
        "Muzzarella", "Napolitana", "Fugazzeta", "Empanada carne", "Empanada jamón",
        "Coca 1.5L", "Agua 500", "Extra queso"
    };
    private static final double[] PRECIOS = {650, 720, 780, 120, 120, 250, 80, 150};
    private static final double[] COSTOS = {220, 250, 270, 45, 45, 140, 30, 40};

    private static int fails = 0;
    private static int warns = 0;
    private static final List<String> log = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        File db = new File("qa-reports/caja_informes_stress.db").getAbsoluteFile();
        if (db.exists() && !db.delete()) {
            fail("No se pudo borrar DB previa: " + db);
        }
        db.getParentFile().mkdirs();
        System.setProperty("proyectomago.db.path", db.getAbsolutePath());
        conection.resetSchemaFlagForTests();

        info("DB=" + db.getAbsolutePath());
        seedCatalog();

        LocalDateTime cursor = LocalDateTime.of(2026, 11, 1, 8, 0, 0);
        double totalEfeAll = 0;
        double totalTarAll = 0;
        double totalVentasAll = 0;
        int ventasCount = 0;
        int ticketsOk = 0;

        Random rnd = new Random(42);

        for (int c = 1; c <= CAJAS; c++) {
            double apertura = 1000 + (c * 50);
            String aperturaTs = cursor.format(TS);
            int cajaId = abrirCaja(aperturaTs, apertura);
            info(String.format(Locale.ROOT, "=== Caja #%d id=%d apertura=$%.0f @ %s ===",
                    c, cajaId, apertura, aperturaTs));

            cursor = cursor.plusMinutes(1);
            int nVentas = VENTAS_MIN + rnd.nextInt(VENTAS_MAX - VENTAS_MIN + 1);
            double efeTurno = 0;
            double tarTurno = 0;

            List<List<Pedido>> pedidosParaTickets = new ArrayList<>();

            for (int v = 1; v <= nVentas; v++) {
                String forma = (v % 3 == 0) ? "TARJETA" : "EFECTIVO";
                int lineas = 1 + rnd.nextInt(3);
                List<Pedido> items = new ArrayList<>();
                double subtotalVenta = 0;
                for (int L = 0; L < lineas; L++) {
                    int pi = rnd.nextInt(PRODUCTOS.length);
                    int cant = 1 + rnd.nextInt(3);
                    Pedido p = new Pedido(PRODUCTOS[pi], String.valueOf(PRECIOS[pi]), "QA", cant);
                    items.add(p);
                    subtotalVenta = CajaService.round2(subtotalVenta + p.getSubtotal());
                }
                String ventaTs = cursor.format(TS);
                registrarVenta(ventaTs, items, forma, subtotalVenta);
                if ("TARJETA".equals(forma)) {
                    tarTurno = CajaService.round2(tarTurno + subtotalVenta);
                } else {
                    efeTurno = CajaService.round2(efeTurno + subtotalVenta);
                }
                ventasCount++;
                totalVentasAll = CajaService.round2(totalVentasAll + subtotalVenta);
                cursor = cursor.plusSeconds(30 + rnd.nextInt(40));

                if (pedidosParaTickets.size() < TICKETS_REPARTIDOR) {
                    pedidosParaTickets.add(items);
                }
            }

            // 10 tickets repartidor (mismo estilo venta + nota) — no deben tocar DB
            while (pedidosParaTickets.size() < TICKETS_REPARTIDOR && !pedidosParaTickets.isEmpty()) {
                pedidosParaTickets.add(pedidosParaTickets.get(0));
            }
            for (int t = 0; t < TICKETS_REPARTIDOR; t++) {
                List<Pedido> items = pedidosParaTickets.get(t % pedidosParaTickets.size());
                PrincipalPanel.ClienteVenta cli = new PrincipalPanel.ClienteVenta(
                        0, "Cliente QA " + c, "099" + c + t, "DOC" + c + t, "Calle " + c + " #" + t);
                String ticket = TicketPrinter.buildDeliveryTicket(
                        items, cli.direccion, "Nota repartidor caja " + c + " #" + (t + 1), cli);
                if (ticket == null || !ticket.contains("TICKET REPARTIDOR") || !ticket.contains("TOTAL")) {
                    fail("Ticket repartidor inválido caja=" + c + " t=" + t);
                } else if (!ticket.contains("Cliente:") || !ticket.contains("Nota:")) {
                    fail("Ticket repartidor sin cliente/nota caja=" + c + " t=" + t);
                } else {
                    ticketsOk++;
                }
            }

            // Movimientos: una entrada y una salida
            double entrada = 100;
            double salida = 50;
            registrarMov(cajaId, cursor.format(TS), "ENTRADA", entrada, "Cambio extra QA");
            cursor = cursor.plusMinutes(1);
            registrarMov(cajaId, cursor.format(TS), "SALIDA", salida, "Gasto QA");
            cursor = cursor.plusMinutes(1);

            double efeSvc = CajaService.sumVentasPorFormaDesde(aperturaTs, "EFECTIVO");
            double tarSvc = CajaService.sumVentasPorFormaDesde(aperturaTs, "TARJETA");
            double totalSvc = CajaService.sumVentasDesde(aperturaTs);
            checkEq("caja" + c + ".efe", efeTurno, efeSvc);
            checkEq("caja" + c + ".tar", tarTurno, tarSvc);
            checkEq("caja" + c + ".tot", CajaService.round2(efeTurno + tarTurno), totalSvc);

            // Importante: tras cerrar, la próxima apertura no debe “chupar” ventas viejas.
            // Pero sumVentasDesde(apertura) de ESTA caja aún incluye solo >= apertura.
            // Si hay otra caja abierta previa, fallaría — acá siempre cerramos.

            double esperado = CajaService.round2(apertura + efeTurno + entrada - salida);
            CajaService.CajaAbierta ab = CajaService.getAbierta();
            if (ab == null || ab.id != cajaId) {
                fail("Caja abierta inesperada en turno " + c);
            } else {
                checkEq("caja" + c + ".esperadoSvc", esperado, CajaService.esperadoEnCaja(ab));
            }

            String cierreTs = cursor.format(TS);
            cerrarCaja(cajaId, cierreTs, esperado, esperado);
            info(String.format(Locale.ROOT,
                    "Cerrada #%d ventas=%d efe=$%.0f tar=$%.0f esperado=$%.0f tickets=%d",
                    c, nVentas, efeTurno, tarTurno, esperado, TICKETS_REPARTIDOR));

            totalEfeAll = CajaService.round2(totalEfeAll + efeTurno);
            totalTarAll = CajaService.round2(totalTarAll + tarTurno);

            // Separar cajas en el tiempo
            cursor = cursor.plusHours(2);
            if (CajaService.hayCajaAbierta()) {
                fail("Quedó caja abierta después del cierre #" + c);
            }
        }

        // —— Informes globales vs detalle ——
        double[] det = sumDetalleGlobal();
        checkEq("global.ventas", totalVentasAll, det[0]);
        checkEq("global.efe", totalEfeAll, det[1]);
        checkEq("global.tar", totalTarAll, det[2]);

        double infTotal = sumInformes();
        checkEq("informes.total_vs_detalle", totalVentasAll, infTotal);

        // Choques: no debe haber 2 cajas ABIERTA
        int abiertas = count("SELECT COUNT(*) FROM cajas WHERE estado='ABIERTA'");
        checkEq("cajas.abiertas", 0, abiertas);

        int cerradas = count("SELECT COUNT(*) FROM cajas WHERE estado='CERRADA'");
        checkEq("cajas.cerradas", CAJAS, cerradas);

        // Cada caja cerrada: monto_esperado ≈ apertura + efe + entradas - salidas (recomputado)
        verifyCierresHistoricos();

        // Tickets no deben haber insertado filas fantasma
        checkEq("tickets.ok", CAJAS * TICKETS_REPARTIDOR, ticketsOk);
        info("Ventas totales registradas: " + ventasCount);

        File report = new File("qa-reports/caja_informes_stress.txt");
        try (PrintWriter pw = new PrintWriter(report, StandardCharsets.UTF_8)) {
            for (String line : log) {
                pw.println(line);
            }
            pw.println();
            pw.println("FAILS=" + fails + " WARNS=" + warns);
        }
        System.out.println();
        System.out.println("REPORT " + report.getAbsolutePath());
        System.out.println("FAILS=" + fails + " WARNS=" + warns);
        if (fails > 0) {
            System.exit(1);
        }
    }

    private static void seedCatalog() throws Exception {
        try (Connection cn = new conection().getConnection();
             Statement st = cn.createStatement()) {
            st.executeUpdate("DELETE FROM menuPrecios");
            st.executeUpdate("DELETE FROM venta_detalle");
            st.executeUpdate("DELETE FROM informes");
            st.executeUpdate("DELETE FROM movimientos_caja");
            st.executeUpdate("DELETE FROM cajas");
        }
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(
                     "INSERT INTO menuPrecios (nombre, precio, costo, tipo) VALUES (?,?,?,?)")) {
            for (int i = 0; i < PRODUCTOS.length; i++) {
                ps.setString(1, PRODUCTOS[i]);
                ps.setDouble(2, PRECIOS[i]);
                ps.setDouble(3, COSTOS[i]);
                ps.setString(4, i < 3 ? "Pizza" : (i < 5 ? "Empanada" : (i < 7 ? "Bebida" : "Extra")));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static int abrirCaja(String fecha, double monto) throws Exception {
        String sql = "INSERT INTO cajas (fecha_apertura, monto_apertura, estado) VALUES (?, ?, 'ABIERTA')";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, fecha);
            ps.setDouble(2, monto);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) {
                    throw new IllegalStateException("sin id caja");
                }
                return rs.getInt(1);
            }
        }
    }

    private static void cerrarCaja(int id, String fecha, double esperado, double contado) throws Exception {
        String sql = "UPDATE cajas SET fecha_cierre=?, monto_esperado=?, monto_contado=?, diferencia=?, estado='CERRADA' "
                + "WHERE id=? AND estado='ABIERTA'";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, fecha);
            ps.setDouble(2, esperado);
            ps.setDouble(3, contado);
            ps.setDouble(4, CajaService.round2(contado - esperado));
            ps.setInt(5, id);
            int n = ps.executeUpdate();
            if (n != 1) {
                fail("cerrarCaja id=" + id + " updated=" + n);
            }
        }
    }

    private static void registrarMov(int cajaId, String fecha, String tipo, double monto, String concepto)
            throws Exception {
        String sql = "INSERT INTO movimientos_caja (caja_id, fecha, tipo, monto, concepto) VALUES (?,?,?,?,?)";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, cajaId);
            ps.setString(2, fecha);
            ps.setString(3, tipo);
            ps.setDouble(4, monto);
            ps.setString(5, concepto);
            ps.executeUpdate();
        }
    }

    private static void registrarVenta(String ahora, List<Pedido> items, String formaPago, double total)
            throws Exception {
        String dia = ahora.substring(0, 10);
        String sqlMeta = "SELECT COALESCE(tipo,'Otro') AS tipo, COALESCE(costo,0) AS costo "
                + "FROM menuPrecios WHERE nombre=? LIMIT 1";
        String sqlIns = "INSERT INTO venta_detalle "
                + "(fecha, producto, tipo, cantidad, precio_unit, costo_unit, subtotal, costo_total, "
                + "cliente_id, cliente_celular, cliente_documento, forma_pago) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)";
        String sqlUpdInf = "UPDATE informes SET total = total + ? WHERE DATE(fecha) = ?";
        String sqlInsInf = "INSERT INTO informes (fecha, fechaActivo, total) VALUES (?,?,?)";

        try (Connection cn = new conection().getConnection()) {
            cn.setAutoCommit(false);
            try {
                try (PreparedStatement up = cn.prepareStatement(sqlUpdInf)) {
                    up.setDouble(1, total);
                    up.setString(2, dia);
                    if (up.executeUpdate() == 0) {
                        try (PreparedStatement ins = cn.prepareStatement(sqlInsInf)) {
                            ins.setString(1, ahora);
                            ins.setString(2, ahora);
                            ins.setDouble(3, total);
                            ins.executeUpdate();
                        }
                    }
                }
                double suma = 0;
                for (Pedido p : items) {
                    String tipo = "Otro";
                    double costoUnit = 0;
                    try (PreparedStatement meta = cn.prepareStatement(sqlMeta)) {
                        meta.setString(1, p.getNombreProd());
                        try (ResultSet rs = meta.executeQuery()) {
                            if (rs.next()) {
                                tipo = rs.getString("tipo");
                                costoUnit = rs.getDouble("costo");
                            }
                        }
                    }
                    double sub = CajaService.round2(p.getSubtotal());
                    suma = CajaService.round2(suma + sub);
                    try (PreparedStatement ins = cn.prepareStatement(sqlIns)) {
                        ins.setString(1, ahora);
                        ins.setString(2, p.getNombreProd());
                        ins.setString(3, tipo);
                        ins.setInt(4, p.getCantidad());
                        ins.setDouble(5, p.getPrecioUnitario());
                        ins.setDouble(6, costoUnit);
                        ins.setDouble(7, sub);
                        ins.setDouble(8, costoUnit * p.getCantidad());
                        ins.setObject(9, null);
                        ins.setString(10, null);
                        ins.setString(11, null);
                        ins.setString(12, formaPago);
                        ins.executeUpdate();
                    }
                }
                if (Math.abs(suma - total) > 0.009) {
                    throw new IllegalStateException("suma líneas != total");
                }
                cn.commit();
            } catch (Exception ex) {
                cn.rollback();
                throw ex;
            } finally {
                cn.setAutoCommit(true);
            }
        }
    }

    private static double[] sumDetalleGlobal() throws Exception {
        String sql = "SELECT COALESCE(SUM(subtotal),0), "
                + "COALESCE(SUM(CASE WHEN upper(COALESCE(NULLIF(trim(forma_pago),''),'EFECTIVO'))='TARJETA' "
                + "THEN subtotal ELSE 0 END),0), "
                + "COALESCE(SUM(CASE WHEN upper(COALESCE(NULLIF(trim(forma_pago),''),'EFECTIVO'))<>'TARJETA' "
                + "THEN subtotal ELSE 0 END),0) FROM venta_detalle";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            double tot = rs.getDouble(1);
            double tar = rs.getDouble(2);
            double efe = rs.getDouble(3);
            return new double[]{tot, efe, tar};
        }
    }

    private static double sumInformes() throws Exception {
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement("SELECT COALESCE(SUM(total),0) FROM informes");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getDouble(1);
        }
    }

    private static int count(String sql) throws Exception {
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void verifyCierresHistoricos() throws Exception {
        String sql = "SELECT id, fecha_apertura, monto_apertura, fecha_cierre, monto_esperado FROM cajas "
                + "WHERE estado='CERRADA' ORDER BY id";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("id");
                String ap = rs.getString("fecha_apertura");
                String ci = rs.getString("fecha_cierre");
                double apertura = rs.getDouble("monto_apertura");
                double esperadoDb = rs.getDouble("monto_esperado");

                double efe = sumRangoForma(ap, ci, "EFECTIVO");
                double ent = sumMovRango(id, "ENTRADA");
                double sal = sumMovRango(id, "SALIDA");
                double esperado = CajaService.round2(apertura + efe + ent - sal);
                checkEq("hist.caja" + id + ".esperado", esperado, esperadoDb);

                // Tarjeta del turno no debe estar dentro del esperado
                double tar = sumRangoForma(ap, ci, "TARJETA");
                if (tar > 0 && Math.abs(esperadoDb - (apertura + efe + tar + ent - sal)) < 0.009) {
                    fail("hist.caja" + id + " parece incluir tarjeta en el arqueo");
                }
            }
        }
    }

    private static double sumRangoForma(String desde, String hasta, String forma) throws Exception {
        String sql;
        if ("EFECTIVO".equals(forma)) {
            sql = "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha >= ? AND fecha <= ? "
                    + "AND (forma_pago IS NULL OR trim(forma_pago)='' OR upper(forma_pago)='EFECTIVO')";
        } else {
            sql = "SELECT COALESCE(SUM(subtotal),0) FROM venta_detalle WHERE fecha >= ? AND fecha <= ? "
                    + "AND upper(forma_pago)=?";
        }
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, desde);
            ps.setString(2, hasta);
            if (!"EFECTIVO".equals(forma)) {
                ps.setString(3, forma);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        }
    }

    private static double sumMovRango(int cajaId, String tipo) throws Exception {
        String sql = "SELECT COALESCE(SUM(monto),0) FROM movimientos_caja WHERE caja_id=? AND tipo=?";
        try (Connection cn = new conection().getConnection();
             PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, cajaId);
            ps.setString(2, tipo);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        }
    }

    private static void checkEq(String name, double expected, double actual) {
        if (Math.abs(CajaService.round2(expected) - CajaService.round2(actual)) > 0.009) {
            fail(name + " expected=" + expected + " actual=" + actual);
        } else {
            info("OK " + name + "=" + actual);
        }
    }

    private static void checkEq(String name, int expected, int actual) {
        if (expected != actual) {
            fail(name + " expected=" + expected + " actual=" + actual);
        } else {
            info("OK " + name + "=" + actual);
        }
    }

    private static void info(String msg) {
        log.add("INFO  " + msg);
        System.out.println("INFO  " + msg);
    }

    private static void fail(String msg) {
        fails++;
        log.add("FAIL  " + msg);
        System.out.println("FAIL  " + msg);
    }
}
