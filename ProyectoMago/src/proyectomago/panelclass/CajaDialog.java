package proyectomago.panelclass;

import connectDatabase.conection;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Apertura / cierre de caja y movimientos informales (entró / salió).
 */
public class CajaDialog extends JDialog {

    private final DefaultTableModel modelMov;
    private final JTable tableMov;
    private final JLabel lblEstado = new JLabel(" ");
    private final JLabel lblResumen = new JLabel(" ");
    private final JTextField txtMonto = new JTextField(10);
    private final JTextField txtConcepto = new JTextField(18);
    private final JComboBox<String> comboTipo = new JComboBox<>(new String[]{"ENTRADA", "SALIDA"});

    private Integer cajaIdAbierta;
    private double montoApertura;
    private String fechaApertura;
    private final PrincipalPanel pos;

    public CajaDialog(JFrame owner) {
        this(owner, null);
    }

    public CajaDialog(JFrame owner, PrincipalPanel pos) {
        super(owner, "Caja del día", true);
        this.pos = pos;
        setSize(720, 520);
        setLocationRelativeTo(owner);
        getContentPane().setBackground(UiTheme.BG);
        setLayout(new BorderLayout(12, 12));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        modelMov = new DefaultTableModel(new Object[]{"ID", "Hora", "Tipo", "Monto", "Concepto"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tableMov = new JTable(modelMov);
        tableMov.setFont(UiTheme.BODY);
        tableMov.setRowHeight(26);
        tableMov.getTableHeader().setFont(UiTheme.BODY_BOLD);
        tableMov.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tableMov.getColumnModel().getColumn(0).setMinWidth(0);
        tableMov.getColumnModel().getColumn(0).setMaxWidth(0);
        tableMov.getColumnModel().getColumn(0).setPreferredWidth(0);

        add(buildHeader(), BorderLayout.NORTH);
        add(new JScrollPane(tableMov), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        refrescar();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 10));
        header.setOpaque(false);

        lblEstado.setFont(UiTheme.HEADING);
        lblEstado.setForeground(UiTheme.INK);
        lblResumen.setFont(UiTheme.BODY);
        lblResumen.setForeground(UiTheme.MUTED);

        JPanel titles = new JPanel(new BorderLayout());
        titles.setOpaque(false);
        titles.add(lblEstado, BorderLayout.NORTH);
        titles.add(lblResumen, BorderLayout.SOUTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JButton btnAbrir = primaryButton("Abrir caja");
        JButton btnCerrar = secondaryButton("Cerrar caja");
        btnAbrir.addActionListener(e -> abrirCaja());
        btnCerrar.addActionListener(e -> cerrarCaja());
        actions.add(btnAbrir);
        actions.add(btnCerrar);

        header.add(titles, BorderLayout.CENTER);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(0, 10));
        footer.setOpaque(false);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        form.setBorder(UiTheme.cardBorder());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;

        c.gridx = 0; c.gridy = 0;
        form.add(label("Tipo"), c);
        c.gridx = 1;
        UiTheme.styleCombo(comboTipo);
        comboTipo.setPreferredSize(new Dimension(120, 32));
        form.add(comboTipo, c);

        c.gridx = 2;
        form.add(label("Monto"), c);
        c.gridx = 3;
        styleField(txtMonto);
        form.add(txtMonto, c);

        c.gridx = 0; c.gridy = 1;
        form.add(label("Concepto"), c);
        c.gridx = 1; c.gridwidth = 3; c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        styleField(txtConcepto);
        form.add(txtConcepto, c);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton btnMov = primaryButton("Registrar movimiento");
        JButton btnCerrar = secondaryButton("Cerrar ventana");
        btnMov.addActionListener(e -> registrarMovimiento());
        btnCerrar.addActionListener(e -> dispose());
        actions.add(btnMov);
        actions.add(btnCerrar);

        c.gridx = 0; c.gridy = 2; c.gridwidth = 4; c.weightx = 0; c.fill = GridBagConstraints.NONE;
        form.add(actions, c);

        footer.add(form, BorderLayout.CENTER);
        return footer;
    }

    private void refrescar() {
        cajaIdAbierta = null;
        montoApertura = 0;
        fechaApertura = null;
        modelMov.setRowCount(0);

        String sqlCaja = "SELECT id, fecha_apertura, monto_apertura FROM cajas "
                + "WHERE estado = 'ABIERTA' ORDER BY id DESC LIMIT 1";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sqlCaja);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                cajaIdAbierta = rs.getInt("id");
                montoApertura = rs.getDouble("monto_apertura");
                fechaApertura = rs.getString("fecha_apertura");
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al leer caja: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (cajaIdAbierta == null) {
            lblEstado.setText("Caja cerrada");
            lblEstado.setForeground(UiTheme.MUTED);
            lblResumen.setText("Abrí la caja para empezar el día y registrar movimientos.");
            return;
        }

        cargarMovimientos();
        actualizarResumen();
    }

    private void cargarMovimientos() {
        modelMov.setRowCount(0);
        String sql = "SELECT id, fecha, tipo, monto, concepto FROM movimientos_caja "
                + "WHERE caja_id = ? ORDER BY id DESC";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, cajaIdAbierta);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String fecha = rs.getString("fecha");
                    String hora = fecha != null && fecha.length() >= 19 ? fecha.substring(11, 19) : fecha;
                    modelMov.addRow(new Object[]{
                        rs.getInt("id"),
                        hora,
                        rs.getString("tipo"),
                        "$" + String.format("%.0f", rs.getDouble("monto")),
                        rs.getString("concepto")
                    });
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al cargar movimientos: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void actualizarResumen() {
        double entradas = CajaService.sumMovimientos(cajaIdAbierta, "ENTRADA");
        double salidas = CajaService.sumMovimientos(cajaIdAbierta, "SALIDA");
        double ventasEfectivo = CajaService.sumVentasPorFormaDesde(fechaApertura, "EFECTIVO");
        double ventasTarjeta = CajaService.sumVentasPorFormaDesde(fechaApertura, "TARJETA");
        double ventasTransferencia = CajaService.sumVentasPorFormaDesde(fechaApertura, "TRANSFERENCIA");
        double esperado = CajaService.round2(montoApertura + ventasEfectivo + entradas - salidas);

        lblEstado.setText("Caja abierta · #" + cajaIdAbierta);
        lblEstado.setForeground(UiTheme.SUCCESS);
        lblResumen.setText(String.format(
                "<html>Apertura $%.0f · Efectivo $%.0f · Tarjeta $%.0f · Transf. $%.0f · Entradas $%.0f · Salidas $%.0f<br>"
                        + "<b>Esperado en efectivo $%.0f</b> (tarjeta/transf. no suman al arqueo)</html>",
                montoApertura, ventasEfectivo, ventasTarjeta, ventasTransferencia, entradas, salidas, esperado));
    }

    private void abrirCaja() {
        if (cajaIdAbierta != null) {
            JOptionPane.showMessageDialog(this, "Ya hay una caja abierta. Cerrala antes de abrir otra.");
            return;
        }

        String montoTxt = JOptionPane.showInputDialog(this,
                "Monto inicial en caja (efectivo al abrir):", "0");
        if (montoTxt == null) {
            return;
        }
        Double monto = parseMonto(montoTxt.trim());
        if (monto == null || monto < 0) {
            JOptionPane.showMessageDialog(this, "Ingresá un monto válido (0 o más).");
            return;
        }

        String ahora = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String sql = "INSERT INTO cajas (fecha_apertura, monto_apertura, estado) VALUES (?, ?, 'ABIERTA')";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, ahora);
            ps.setDouble(2, monto);
            ps.executeUpdate();
            JOptionPane.showMessageDialog(this, "Caja abierta con $" + String.format("%.0f", monto));
            refrescar();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al abrir caja: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void cerrarCaja() {
        if (cajaIdAbierta == null) {
            JOptionPane.showMessageDialog(this, "No hay caja abierta para cerrar.");
            return;
        }

        if (pos != null && pos.countPendientesConItems() > 0) {
            boolean ok = pos.resolverPendientesParaCierre(this);
            if (!ok) {
                if (pos.countPendientesConItems() > 0) {
                    JOptionPane.showMessageDialog(this,
                            "Quedan ventas pendientes. Cerrá esta ventana, cobralas o eliminalas, y volvé a cerrar caja.");
                    dispose();
                }
                return;
            }
        }

        double entradas = CajaService.sumMovimientos(cajaIdAbierta, "ENTRADA");
        double salidas = CajaService.sumMovimientos(cajaIdAbierta, "SALIDA");
        double ventasEfectivo = CajaService.sumVentasPorFormaDesde(fechaApertura, "EFECTIVO");
        double ventasTarjeta = CajaService.sumVentasPorFormaDesde(fechaApertura, "TARJETA");
        double ventasTransferencia = CajaService.sumVentasPorFormaDesde(fechaApertura, "TRANSFERENCIA");
        double esperado = CajaService.round2(montoApertura + ventasEfectivo + entradas - salidas);

        String contadoTxt = JOptionPane.showInputDialog(this,
                "Resumen del turno\n"
                        + "Apertura: $" + String.format("%.0f", montoApertura) + "\n"
                        + "Ventas efectivo: $" + String.format("%.0f", ventasEfectivo) + "\n"
                        + "Ventas tarjeta: $" + String.format("%.0f", ventasTarjeta) + "\n"
                        + "Ventas transferencia: $" + String.format("%.0f", ventasTransferencia)
                        + "\n(tarjeta/transf. no suman al arqueo)\n"
                        + "Entradas: $" + String.format("%.0f", entradas) + "\n"
                        + "Salidas: $" + String.format("%.0f", salidas) + "\n"
                        + "────────────────\n"
                        + "Esperado en efectivo: $" + String.format("%.0f", esperado)
                        + "\n\n¿Cuánto contaste en efectivo?",
                String.format("%.0f", esperado));
        if (contadoTxt == null) {
            return;
        }
        Double contado = parseMonto(contadoTxt.trim());
        if (contado == null || contado < 0) {
            JOptionPane.showMessageDialog(this, "Ingresá un monto contado válido (0 o más).");
            return;
        }

        double diferencia = CajaService.round2(contado - esperado);
        if (!CajaService.montosCierran(contado, esperado)) {
            int forzar = JOptionPane.showConfirmDialog(this,
                    "La caja NO cierra.\n"
                            + "Esperado: $" + String.format("%.0f", esperado) + "\n"
                            + "Contado: $" + String.format("%.0f", contado) + "\n"
                            + "Diferencia: $" + String.format("%.0f", diferencia)
                            + "\n\nRecontá el efectivo.\n"
                            + "¿Forzar el cierre igual con esta diferencia?",
                    "Caja no cierra",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (forzar != JOptionPane.YES_OPTION) {
                return;
            }
        }

        Integer cajaIdCerrada = cajaIdAbierta;
        String fechaAperturaTurno = fechaApertura;
        String ahora = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String sql = "UPDATE cajas SET fecha_cierre = ?, monto_esperado = ?, monto_contado = ?, "
                + "diferencia = ?, estado = 'CERRADA' WHERE id = ? AND estado = 'ABIERTA'";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, ahora);
            ps.setDouble(2, esperado);
            ps.setDouble(3, contado);
            ps.setDouble(4, diferencia);
            ps.setInt(5, cajaIdAbierta);
            int n = ps.executeUpdate();
            if (n == 0) {
                JOptionPane.showMessageDialog(this, "La caja ya no estaba abierta. Refrescá e intentá de nuevo.");
                refrescar();
                return;
            }

            String msg = "Caja cerrada.\n\n"
                    + "Efectivo esperado: $" + String.format("%.0f", esperado) + "\n"
                    + "Efectivo contado: $" + String.format("%.0f", contado) + "\n"
                    + "Diferencia efectivo: $" + String.format("%.0f", diferencia) + "\n"
                    + "Ventas con tarjeta: $" + String.format("%.0f", ventasTarjeta) + "\n"
                    + "Ventas por transferencia: $" + String.format("%.0f", ventasTransferencia);
            JOptionPane.showMessageDialog(this, msg, "Cierre de caja", JOptionPane.INFORMATION_MESSAGE);

            int imprimir = JOptionPane.showConfirmDialog(this,
                    "¿Querés imprimir el ticket de cierre de caja?",
                    "Imprimir ticket",
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.QUESTION_MESSAGE);
            if (imprimir == JOptionPane.YES_OPTION) {
                String ticket = TicketPrinter.buildCierreCajaTicket(
                        cajaIdCerrada,
                        fechaAperturaTurno,
                        ahora,
                        montoApertura,
                        ventasEfectivo,
                        ventasTarjeta,
                        ventasTransferencia,
                        entradas,
                        salidas,
                        esperado,
                        contado,
                        diferencia);
                TicketPrinter.PrintResult result = TicketPrinter.printCopies(ticket, 1);
                if (!result.printed) {
                    JOptionPane.showMessageDialog(this,
                            result.message + "\n\n" + result.ticketText,
                            "Ticket de cierre",
                            JOptionPane.INFORMATION_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(this, result.message);
                }
            }

            refrescar();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al cerrar caja: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void registrarMovimiento() {
        if (cajaIdAbierta == null) {
            JOptionPane.showMessageDialog(this, "Abrí la caja antes de registrar movimientos.");
            return;
        }

        Double monto = parseMonto(txtMonto.getText().trim());
        String concepto = txtConcepto.getText().trim();
        if (monto == null || monto <= 0) {
            JOptionPane.showMessageDialog(this, "Ingresá un monto mayor a 0.");
            return;
        }
        if (concepto.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Ingresá un concepto (ej: pago delivery, cambio, gasto).");
            return;
        }

        String tipo = String.valueOf(comboTipo.getSelectedItem());
        String ahora = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        String sql = "INSERT INTO movimientos_caja (caja_id, fecha, tipo, monto, concepto) VALUES (?, ?, ?, ?, ?)";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, cajaIdAbierta);
            ps.setString(2, ahora);
            ps.setString(3, tipo);
            ps.setDouble(4, monto);
            ps.setString(5, concepto);
            ps.executeUpdate();
            txtMonto.setText("");
            txtConcepto.setText("");
            cargarMovimientos();
            actualizarResumen();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al registrar: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static Double parseMonto(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(texto.replace(",", ".").replace("$", "").trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.BODY_BOLD);
        l.setForeground(UiTheme.INK);
        return l;
    }

    private static void styleField(JTextField f) {
        f.setFont(UiTheme.BODY);
        f.setBorder(UiTheme.fieldBorder());
        f.setBackground(UiTheme.SURFACE_ALT);
        f.setForeground(UiTheme.INK);
        f.setCaretColor(UiTheme.ACCENT);
        f.setPreferredSize(new Dimension(10, 34));
    }

    private static JButton primaryButton(String text) {
        return UiTheme.primaryButton(text);
    }

    private static JButton secondaryButton(String text) {
        return UiTheme.secondaryButton(text);
    }
}
