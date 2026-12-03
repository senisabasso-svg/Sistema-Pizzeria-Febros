package proyectomago.panelclass;

import connectDatabase.conection;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SpinnerDateModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * Informes visuales: KPIs, donuts y detalle expandible por caja/vendedor.
 */
public class InformesDialog extends JDialog {

    private final DefaultMutableTreeNode treeRoot = new DefaultMutableTreeNode("Cajas");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(treeRoot);
    private final JTree treeCajas = new JTree(treeModel);
    private final List<CajaResumen> cajasVisibles = new ArrayList<>();

    private final JSpinner spinDesde;
    private final JSpinner spinHasta;
    private final JComboBox<String> comboTipo = new JComboBox<>();
    private final JTextField txtGananciaMin = new JTextField(8);
    private final DonutChartPanel chartTipo = new DonutChartPanel();
    private final DonutChartPanel chartResultado = new DonutChartPanel();

    private final JLabel kpiVentas = new JLabel("$0");
    private final JLabel kpiCosto = new JLabel("$0");
    private final JLabel kpiGanancia = new JLabel("$0");
    private final JLabel kpiMargen = new JLabel("0%");
    private final JLabel kpiEfectivo = new JLabel("$0");
    private final JLabel kpiTarjeta = new JLabel("$0");
    private final JLabel kpiTransferencia = new JLabel("$0");
    private final JLabel lblHint = new JLabel(" ");

    private static final DateTimeFormatter SQL_DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String[] TIPOS_BASE;

    static {
        TIPOS_BASE = new String[Catalogos.TIPOS_PRODUCTO.length + 1];
        TIPOS_BASE[0] = "Todos";
        System.arraycopy(Catalogos.TIPOS_PRODUCTO, 0, TIPOS_BASE, 1, Catalogos.TIPOS_PRODUCTO.length);
    }

    private double lastVentas;
    private double lastCosto;
    private double lastGanancia;

    public InformesDialog(JFrame owner) {
        super(owner, "Informes almacén · ventas y ganancia", true);
        setSize(1180, 880);
        setMinimumSize(new Dimension(1020, 760));
        setLocationRelativeTo(owner);
        getContentPane().setBackground(UiTheme.BG);
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        Calendar cal = Calendar.getInstance();
        Date hoy = cal.getTime();
        cal.add(Calendar.DAY_OF_MONTH, -29);
        Date hace30 = cal.getTime();

        spinDesde = new JSpinner(new SpinnerDateModel(hace30, null, null, Calendar.DAY_OF_MONTH));
        spinHasta = new JSpinner(new SpinnerDateModel(hoy, null, null, Calendar.DAY_OF_MONTH));
        spinDesde.setEditor(new JSpinner.DateEditor(spinDesde, "dd/MM/yyyy"));
        spinHasta.setEditor(new JSpinner.DateEditor(spinHasta, "dd/MM/yyyy"));

        styleTree(treeCajas);
        treeCajas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                TreePath path = treeCajas.getPathForLocation(e.getX(), e.getY());
                if (path == null) {
                    return;
                }
                Object last = path.getLastPathComponent();
                if (!(last instanceof DefaultMutableTreeNode)) {
                    return;
                }
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) last;
                if (!(node.getUserObject() instanceof CajaResumen)) {
                    return;
                }
                // Un clic en la caja: expandir/colapsar para ver sus ventas.
                if (treeCajas.isExpanded(path)) {
                    treeCajas.collapsePath(path);
                } else {
                    treeCajas.expandPath(path);
                }
            }
        });

        chartTipo.setTitle("Ventas por tipo");
        chartResultado.setTitle("Resultado del período");
        chartTipo.setPreferredSize(new Dimension(10, 200));
        chartResultado.setPreferredSize(new Dimension(10, 200));

        JPanel north = new JPanel(new BorderLayout(0, 10));
        north.setOpaque(false);
        north.add(buildTopBar(), BorderLayout.NORTH);
        north.add(buildKpis(), BorderLayout.SOUTH);

        JPanel charts = new JPanel(new GridLayout(1, 2, 12, 0));
        charts.setOpaque(false);
        charts.add(chartTipo);
        charts.add(chartResultado);
        charts.setPreferredSize(new Dimension(10, 200));
        charts.setMaximumSize(new Dimension(Integer.MAX_VALUE, 210));

        JPanel detail = new UiTheme.RoundedPanel(16, UiTheme.SURFACE, UiTheme.BORDER);
        detail.setLayout(new BorderLayout(0, 8));
        detail.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        JLabel detailTitle = new JLabel("Detalle por caja · clic en una caja para expandir sus ventas");
        detailTitle.setFont(UiTheme.HEADING);
        detailTitle.setForeground(UiTheme.INK);
        JScrollPane scroll = new JScrollPane(treeCajas);
        UiTheme.styleScroll(scroll);
        detail.add(detailTitle, BorderLayout.NORTH);
        detail.add(scroll, BorderLayout.CENTER);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.add(charts, BorderLayout.NORTH);
        center.add(detail, BorderLayout.CENTER);

        add(north, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        cargarTiposCombo();
        buscar();
    }

    private JPanel buildTopBar() {
        JPanel shell = new UiTheme.RoundedPanel(16, UiTheme.SURFACE, UiTheme.BORDER);
        shell.setLayout(new BorderLayout(0, 8));
        shell.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        JLabel title = new JLabel("Informes");
        title.setFont(UiTheme.HEADING);
        title.setForeground(UiTheme.INK);
        JLabel sub = new JLabel("Ventas, costos y margen del período · agrupado por caja");
        sub.setFont(UiTheme.SMALL);
        sub.setForeground(UiTheme.MUTED);
        JPanel texts = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        texts.setOpaque(false);
        texts.add(title);
        texts.add(sub);
        titleRow.add(texts, BorderLayout.WEST);

        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 4, 2, 4);
        c.anchor = GridBagConstraints.WEST;

        c.gridx = 0;
        c.gridy = 0;
        row.add(label("Desde"), c);
        c.gridx = 1;
        styleSpinner(spinDesde);
        row.add(spinDesde, c);

        c.gridx = 2;
        row.add(label("Hasta"), c);
        c.gridx = 3;
        styleSpinner(spinHasta);
        row.add(spinHasta, c);

        c.gridx = 4;
        row.add(label("Tipo"), c);
        c.gridx = 5;
        UiTheme.styleCombo(comboTipo);
        comboTipo.setPreferredSize(new Dimension(120, 36));
        row.add(comboTipo, c);

        c.gridx = 6;
        row.add(label("Gan. mín."), c);
        c.gridx = 7;
        styleField(txtGananciaMin);
        txtGananciaMin.setToolTipText("Solo cajas con ganancia ≥ este monto (vacío = sin filtro)");
        row.add(txtGananciaMin, c);

        JButton btnBuscar = primaryButton("Aplicar");
        btnBuscar.addActionListener(e -> buscar());
        c.gridx = 8;
        row.add(btnBuscar, c);

        c.gridx = 9;
        JPanel atajos = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        atajos.setOpaque(false);
        atajos.add(chip("Hoy", this::rangoHoy));
        atajos.add(chip("7 días", this::rango7Dias));
        atajos.add(chip("30 días", this::rango30Dias));
        atajos.add(chip("Mes", this::rangoMes));
        atajos.add(chip("Todo", this::rangoTodo));
        row.add(atajos, c);

        shell.add(titleRow, BorderLayout.NORTH);
        shell.add(row, BorderLayout.CENTER);
        return shell;
    }

    private JPanel buildKpis() {
        JPanel row = new JPanel(new GridLayout(1, 7, 6, 0));
        row.setOpaque(false);
        row.add(compactKpi("Ventas", kpiVentas, UiTheme.INK));
        row.add(compactKpi("Efectivo", kpiEfectivo, UiTheme.INK));
        row.add(compactKpi("Tarjeta", kpiTarjeta, UiTheme.ACCENT));
        row.add(compactKpi("Transf.", kpiTransferencia, UiTheme.ACCENT));
        row.add(compactKpi("Costo", kpiCosto, UiTheme.MUTED));
        row.add(compactKpi("Ganancia", kpiGanancia, UiTheme.SUCCESS));
        row.add(compactKpi("Margen", kpiMargen, UiTheme.ACCENT));
        return row;
    }

    private static JPanel compactKpi(String title, JLabel valueLabel, Color valueColor) {
        JPanel card = new UiTheme.RoundedPanel(12, UiTheme.SURFACE, UiTheme.BORDER);
        card.setLayout(new BorderLayout(0, 2));
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel t = new JLabel(title.toUpperCase());
        t.setFont(UiTheme.SMALL_BOLD);
        t.setForeground(UiTheme.MUTED);
        valueLabel.setFont(UiTheme.KPI);
        valueLabel.setForeground(valueColor);
        card.add(t, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);

        lblHint.setFont(UiTheme.SMALL);
        lblHint.setForeground(UiTheme.MUTED);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        JButton btnExcel = secondaryButton("Exportar Excel");
        JButton btnVista = secondaryButton("Vista para imprimir");
        JButton btnCerrar = primaryButton("Cerrar");
        btnExcel.addActionListener(e -> exportarExcel());
        btnVista.addActionListener(e -> mostrarVistaImpresion());
        btnCerrar.addActionListener(e -> dispose());
        actions.add(btnExcel);
        actions.add(btnVista);
        actions.add(btnCerrar);

        footer.add(lblHint, BorderLayout.WEST);
        footer.add(actions, BorderLayout.EAST);
        return footer;
    }

    private void cargarTiposCombo() {
        comboTipo.removeAllItems();
        for (String t : TIPOS_BASE) {
            comboTipo.addItem(t);
        }
        String sql = "SELECT DISTINCT tipo FROM menuPrecios WHERE tipo IS NOT NULL AND TRIM(tipo) <> '' "
                + "UNION SELECT DISTINCT tipo FROM venta_detalle WHERE tipo IS NOT NULL AND TRIM(tipo) <> '' "
                + "ORDER BY 1";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String tipo = rs.getString(1);
                if (tipo == null) {
                    continue;
                }
                boolean exists = false;
                for (int i = 0; i < comboTipo.getItemCount(); i++) {
                    if (tipo.equalsIgnoreCase(comboTipo.getItemAt(i))) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    comboTipo.addItem(tipo);
                }
            }
        } catch (SQLException ignored) {
            // Keep base list.
        }
        comboTipo.setSelectedIndex(0);
    }

    private void rangoHoy() {
        Date hoy = new Date();
        spinDesde.setValue(hoy);
        spinHasta.setValue(hoy);
        buscar();
    }

    private void rango7Dias() {
        Calendar cal = Calendar.getInstance();
        Date hasta = cal.getTime();
        cal.add(Calendar.DAY_OF_MONTH, -6);
        spinDesde.setValue(cal.getTime());
        spinHasta.setValue(hasta);
        buscar();
    }

    private void rango30Dias() {
        Calendar cal = Calendar.getInstance();
        Date hasta = cal.getTime();
        cal.add(Calendar.DAY_OF_MONTH, -29);
        spinDesde.setValue(cal.getTime());
        spinHasta.setValue(hasta);
        buscar();
    }

    private void rangoMes() {
        Calendar cal = Calendar.getInstance();
        Date hasta = cal.getTime();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        spinDesde.setValue(cal.getTime());
        spinHasta.setValue(hasta);
        buscar();
    }

    private void rangoTodo() {
        Calendar cal = Calendar.getInstance();
        Date hasta = cal.getTime();
        cal.set(2000, Calendar.JANUARY, 1);
        spinDesde.setValue(cal.getTime());
        spinHasta.setValue(hasta);
        buscar();
    }

    private void buscar() {
        treeRoot.removeAllChildren();
        cajasVisibles.clear();

        Date desdeDate = (Date) spinDesde.getValue();
        Date hastaDate = (Date) spinHasta.getValue();
        if (desdeDate.after(hastaDate)) {
            JOptionPane.showMessageDialog(this, "La fecha «Desde» no puede ser posterior a «Hasta».");
            treeModel.reload(treeRoot);
            return;
        }

        LocalDate desde = toLocalDate(desdeDate);
        LocalDate hasta = toLocalDate(hastaDate);
        String tipoFiltro = String.valueOf(comboTipo.getSelectedItem());
        boolean filtrarTipo = tipoFiltro != null && !"Todos".equalsIgnoreCase(tipoFiltro);
        Double gananciaMin = parseMonto(txtGananciaMin.getText().trim());

        double sumVentas = 0;
        double sumCosto = 0;
        double sumEfe = 0;
        double sumTar = 0;
        double sumTrf = 0;
        int cajasCount = 0;

        String sqlCajas = "SELECT id, fecha_apertura, fecha_cierre, estado, "
                + "COALESCE(NULLIF(trim(vendedor), ''), 'Sin vendedor') AS vendedor "
                + "FROM cajas "
                + "WHERE DATE(fecha_apertura) <= ? "
                + "AND (fecha_cierre IS NULL OR DATE(fecha_cierre) >= ?) "
                + "ORDER BY fecha_apertura DESC, id DESC";

        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sqlCajas)) {
            ps.setString(1, hasta.format(SQL_DAY));
            ps.setString(2, desde.format(SQL_DAY));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    CajaResumen caja = new CajaResumen();
                    caja.id = rs.getInt("id");
                    caja.fechaApertura = rs.getString("fecha_apertura");
                    caja.fechaCierre = rs.getString("fecha_cierre");
                    caja.estado = rs.getString("estado");
                    caja.vendedor = rs.getString("vendedor");

                    List<VentaLinea> lineas = cargarVentasCaja(
                            connection, caja.fechaApertura, caja.fechaCierre,
                            filtrarTipo ? tipoFiltro : null);
                    for (VentaLinea linea : lineas) {
                        caja.ventas += linea.subtotal;
                        caja.costo += linea.costoTotal;
                        if ("TARJETA".equalsIgnoreCase(linea.formaPago)) {
                            caja.tarjeta += linea.subtotal;
                        } else if ("TRANSFERENCIA".equalsIgnoreCase(linea.formaPago)) {
                            caja.transferencia += linea.subtotal;
                        } else {
                            caja.efectivo += linea.subtotal;
                        }
                    }
                    caja.lineas = lineas;

                    double ganancia = caja.ventas - caja.costo;
                    if (gananciaMin != null && ganancia < gananciaMin) {
                        continue;
                    }

                    DefaultMutableTreeNode cajaNode = new DefaultMutableTreeNode(caja);
                    if (lineas.isEmpty()) {
                        cajaNode.add(new DefaultMutableTreeNode(
                                new VentaLinea("—", "Sin ventas en este turno", "", 0, 0, 0, "")));
                    } else {
                        for (VentaLinea linea : lineas) {
                            cajaNode.add(new DefaultMutableTreeNode(linea));
                        }
                    }
                    treeRoot.add(cajaNode);
                    cajasVisibles.add(caja);
                    cajasCount++;
                    sumVentas += caja.ventas;
                    sumCosto += caja.costo;
                    sumEfe += caja.efectivo;
                    sumTar += caja.tarjeta;
                    sumTrf += caja.transferencia;
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al consultar cajas: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            treeModel.reload(treeRoot);
            return;
        }

        // Ventas del período que no caen en ninguna caja del rango (huérfanas).
        try (Connection connection = new conection().getConnection()) {
            List<VentaLinea> huerfanas = cargarVentasSinCaja(
                    connection, desde, hasta, filtrarTipo ? tipoFiltro : null, cajasVisibles);
            if (!huerfanas.isEmpty()) {
                CajaResumen sinCaja = new CajaResumen();
                sinCaja.id = -1;
                sinCaja.vendedor = "Sin caja asignada";
                sinCaja.estado = "—";
                sinCaja.fechaApertura = desde.format(SQL_DAY) + " 00:00:00";
                sinCaja.fechaCierre = hasta.format(SQL_DAY) + " 23:59:59";
                for (VentaLinea linea : huerfanas) {
                    sinCaja.ventas += linea.subtotal;
                    sinCaja.costo += linea.costoTotal;
                    if ("TARJETA".equalsIgnoreCase(linea.formaPago)) {
                        sinCaja.tarjeta += linea.subtotal;
                    } else if ("TRANSFERENCIA".equalsIgnoreCase(linea.formaPago)) {
                        sinCaja.transferencia += linea.subtotal;
                    } else {
                        sinCaja.efectivo += linea.subtotal;
                    }
                }
                sinCaja.lineas = huerfanas;
                double ganancia = sinCaja.ventas - sinCaja.costo;
                if (gananciaMin == null || ganancia >= gananciaMin) {
                    DefaultMutableTreeNode node = new DefaultMutableTreeNode(sinCaja);
                    for (VentaLinea linea : huerfanas) {
                        node.add(new DefaultMutableTreeNode(linea));
                    }
                    treeRoot.add(node);
                    cajasVisibles.add(sinCaja);
                    cajasCount++;
                    sumVentas += sinCaja.ventas;
                    sumCosto += sinCaja.costo;
                    sumEfe += sinCaja.efectivo;
                    sumTar += sinCaja.tarjeta;
                    sumTrf += sinCaja.transferencia;
                }
            }
        } catch (SQLException ex) {
            // No bloquea el informe principal.
        }

        Map<String, Double> porTipo = new LinkedHashMap<>();
        for (CajaResumen caja : cajasVisibles) {
            for (VentaLinea linea : caja.lineas) {
                porTipo.merge(linea.tipo, linea.subtotal, Double::sum);
            }
        }

        treeModel.reload(treeRoot);
        treeCajas.expandRow(0);
        treeCajas.collapseRow(0);
        // Dejar solo el root expandido (muestra cajas colapsadas).
        for (int i = treeCajas.getRowCount() - 1; i >= 1; i--) {
            treeCajas.collapseRow(i);
        }
        if (treeRoot.getChildCount() > 0) {
            treeCajas.expandPath(new TreePath(treeRoot.getPath()));
        }

        lastVentas = sumVentas;
        lastCosto = sumCosto;
        lastGanancia = sumVentas - sumCosto;
        double margen = sumVentas > 0 ? (lastGanancia * 100.0 / sumVentas) : 0;

        kpiVentas.setText("$" + money(sumVentas));
        kpiEfectivo.setText("$" + money(sumEfe));
        kpiTarjeta.setText("$" + money(sumTar));
        kpiTransferencia.setText("$" + money(sumTrf));
        kpiCosto.setText("$" + money(sumCosto));
        kpiGanancia.setText("$" + money(lastGanancia));
        kpiGanancia.setForeground(lastGanancia >= 0 ? UiTheme.SUCCESS : UiTheme.ACCENT);
        kpiMargen.setText(Math.round(margen) + "%");

        List<DonutChartPanel.Slice> slicesTipo = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, Double> e : porTipo.entrySet()) {
            slicesTipo.add(new DonutChartPanel.Slice(e.getKey(), e.getValue(), DonutChartPanel.colorAt(i++)));
        }
        if (slicesTipo.isEmpty() && sumVentas > 0) {
            slicesTipo.add(new DonutChartPanel.Slice("Ventas", sumVentas, DonutChartPanel.colorAt(0)));
        }
        chartTipo.setCenter("Total", "$" + money(sumVentas));
        chartTipo.setSlices(slicesTipo);

        List<DonutChartPanel.Slice> slicesRes = new ArrayList<>();
        if (sumCosto > 0 || lastGanancia > 0) {
            if (sumCosto > 0) {
                slicesRes.add(new DonutChartPanel.Slice("Costo", sumCosto, new Color(0x8B5E3C)));
            }
            if (lastGanancia > 0) {
                slicesRes.add(new DonutChartPanel.Slice("Ganancia", lastGanancia, UiTheme.SUCCESS));
            } else if (lastGanancia < 0) {
                slicesRes.add(new DonutChartPanel.Slice("Pérdida", Math.abs(lastGanancia), UiTheme.ACCENT));
            }
        }
        chartResultado.setCenter("Margen", Math.round(margen) + "%");
        chartResultado.setSlices(slicesRes);

        if (cajasCount == 0 && gananciaMin != null) {
            lblHint.setText("Ninguna caja supera la ganancia mínima de $" + money(gananciaMin) + ".");
        } else if (cajasCount == 0) {
            lblHint.setText("No hay cajas ni ventas en ese rango con los filtros actuales.");
        } else {
            lblHint.setText(cajasCount + " caja(s) · clic para expandir las ventas de cada turno.");
        }
    }

    private List<VentaLinea> cargarVentasCaja(Connection connection,
                                             String fechaApertura,
                                             String fechaCierre,
                                             String tipoFiltro) throws SQLException {
        List<VentaLinea> out = new ArrayList<>();
        if (fechaApertura == null || fechaApertura.isBlank()) {
            return out;
        }
        boolean conCierre = fechaCierre != null && !fechaCierre.isBlank();
        String sql = "SELECT fecha, producto, COALESCE(tipo,'Otro') AS tipo, cantidad, subtotal, costo_total, "
                + "COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO') AS forma_pago "
                + "FROM venta_detalle WHERE fecha >= ? "
                + (conCierre ? "AND fecha <= ? " : "")
                + (tipoFiltro != null ? "AND tipo = ? " : "")
                + "ORDER BY fecha, id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int idx = 1;
            ps.setString(idx++, fechaApertura);
            if (conCierre) {
                ps.setString(idx++, fechaCierre);
            }
            if (tipoFiltro != null) {
                ps.setString(idx, tipoFiltro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(leerLinea(rs));
                }
            }
        }
        return out;
    }

    private List<VentaLinea> cargarVentasSinCaja(Connection connection,
                                                 LocalDate desde,
                                                 LocalDate hasta,
                                                 String tipoFiltro,
                                                 List<CajaResumen> cajas) throws SQLException {
        List<VentaLinea> out = new ArrayList<>();
        String sql = "SELECT fecha, producto, COALESCE(tipo,'Otro') AS tipo, cantidad, subtotal, costo_total, "
                + "COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO') AS forma_pago "
                + "FROM venta_detalle WHERE DATE(fecha) >= ? AND DATE(fecha) <= ? "
                + (tipoFiltro != null ? "AND tipo = ? " : "")
                + "ORDER BY fecha, id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, desde.format(SQL_DAY));
            ps.setString(2, hasta.format(SQL_DAY));
            if (tipoFiltro != null) {
                ps.setString(3, tipoFiltro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String fecha = rs.getString("fecha");
                    if (fechaCubiertaPorAlgunaCaja(fecha, cajas)) {
                        continue;
                    }
                    out.add(leerLinea(rs));
                }
            }
        }
        return out;
    }

    private static boolean fechaCubiertaPorAlgunaCaja(String fecha, List<CajaResumen> cajas) {
        if (fecha == null) {
            return false;
        }
        for (CajaResumen caja : cajas) {
            if (caja.id < 0) {
                continue;
            }
            if (caja.fechaApertura != null && fecha.compareTo(caja.fechaApertura) >= 0) {
                if (caja.fechaCierre == null || caja.fechaCierre.isBlank()
                        || fecha.compareTo(caja.fechaCierre) <= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static VentaLinea leerLinea(ResultSet rs) throws SQLException {
        String fecha = rs.getString("fecha");
        String hora = fecha != null && fecha.length() >= 19 ? fecha.substring(11, 19) : "";
        return new VentaLinea(
                hora,
                rs.getString("producto"),
                rs.getString("tipo"),
                rs.getInt("cantidad"),
                rs.getDouble("subtotal"),
                rs.getDouble("costo_total"),
                rs.getString("forma_pago")
        );
    }

    private void exportarExcel() {
        if (cajasVisibles.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No hay datos para exportar. Aplicá un rango con cajas/ventas.");
            return;
        }

        SimpleDateFormat show = new SimpleDateFormat("dd-MM-yyyy");
        String desde = show.format((Date) spinDesde.getValue());
        String hasta = show.format((Date) spinHasta.getValue());
        String sugerido = "informe_" + desde + "_" + hasta + ".xls";

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Exportar informe a Excel");
        chooser.setSelectedFile(new File(sugerido));
        chooser.setFileFilter(new FileNameExtensionFilter("Excel (*.xls)", "xls"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".xls")) {
            file = new File(file.getAbsolutePath() + ".xls");
        }

        try {
            String nombre = ComercioConfig.get().getNombreComercio();
            String tipo = String.valueOf(comboTipo.getSelectedItem());
            List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{"__STYLE__Title", nombre});
            rows.add(new String[]{"Informe de ventas por caja"});
            rows.add(new String[]{"Desde", desde.replace('-', '/')});
            rows.add(new String[]{"Hasta", hasta.replace('-', '/')});
            rows.add(new String[]{"Tipo", tipo});
            rows.add(new String[]{""});
            rows.add(new String[]{"__STYLE__Header", "Resumen", "Monto"});
            rows.add(new String[]{"Ventas", money(lastVentas)});
            rows.add(new String[]{"Costo", money(lastCosto)});
            rows.add(new String[]{"Ganancia", money(lastGanancia)});
            double margen = lastVentas > 0 ? (lastGanancia * 100.0 / lastVentas) : 0;
            rows.add(new String[]{"Margen %", String.valueOf(Math.round(margen))});
            rows.add(new String[]{""});
            rows.add(new String[]{"__STYLE__Header",
                    "Caja", "Vendedor", "Apertura", "Cierre", "Estado",
                    "Ventas", "Efectivo", "Tarjeta", "Transferencia", "Costo", "Ganancia"});

            for (CajaResumen caja : cajasVisibles) {
                double gan = caja.ventas - caja.costo;
                rows.add(new String[]{
                    caja.id > 0 ? String.valueOf(caja.id) : "—",
                    caja.vendedor,
                    fmtFechaHora(caja.fechaApertura),
                    caja.fechaCierre == null || caja.fechaCierre.isBlank() ? "Abierta" : fmtFechaHora(caja.fechaCierre),
                    caja.estado == null ? "" : caja.estado,
                    money(caja.ventas),
                    money(caja.efectivo),
                    money(caja.tarjeta),
                    money(caja.transferencia),
                    money(caja.costo),
                    money(gan)
                });
            }

            ExcelExport.writeSheet(file, "Informe", rows);

            int open = JOptionPane.showConfirmDialog(
                    this,
                    "Informe exportado:\n" + file.getAbsolutePath() + "\n\n¿Abrirlo ahora?",
                    "Excel",
                    JOptionPane.YES_NO_OPTION
            );
            if (open == JOptionPane.YES_OPTION && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(file);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "No se pudo exportar el Excel.\n" + ex.getMessage(),
                    "Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void mostrarVistaImpresion() {
        if (cajasVisibles.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No hay datos para mostrar.");
            return;
        }

        String nombre = ComercioConfig.get().getNombreComercio();
        SimpleDateFormat show = new SimpleDateFormat("dd/MM/yyyy");
        String tipo = String.valueOf(comboTipo.getSelectedItem());
        StringBuilder sb = new StringBuilder();
        sb.append(nombre).append("\n");
        sb.append("INFORME POR CAJA\n");
        sb.append("Desde: ").append(show.format((Date) spinDesde.getValue())).append("\n");
        sb.append("Hasta: ").append(show.format((Date) spinHasta.getValue())).append("\n");
        sb.append("Tipo: ").append(tipo).append("\n");
        sb.append("--------------------------------\n");
        sb.append(String.format("Ventas:    $%s\n", money(lastVentas)));
        sb.append(String.format("Costo:     $%s\n", money(lastCosto)));
        sb.append(String.format("Ganancia:  $%s\n", money(lastGanancia)));
        sb.append("--------------------------------\n");
        for (CajaResumen caja : cajasVisibles) {
            sb.append(caja.toString()).append("\n");
        }

        JTextArea area = new JTextArea(sb.toString(), 18, 48);
        area.setFont(UiTheme.MONO);
        area.setEditable(false);
        int opcion = JOptionPane.showOptionDialog(this, new JScrollPane(area), "Vista del informe",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                new Object[]{"Imprimir", "Cerrar"}, "Cerrar");
        if (opcion == 0) {
            TicketPrinter.PrintResult result = TicketPrinter.printCopies(sb.toString() + "\n\n", 1);
            JOptionPane.showMessageDialog(this, result.message);
        }
    }

    private static String money(double n) {
        return String.format("%.0f", n);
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

    private static LocalDate toLocalDate(Date date) {
        return new java.sql.Date(date.getTime()).toLocalDate();
    }

    private static String fmtFechaHora(String raw) {
        if (raw == null || raw.isBlank()) {
            return "—";
        }
        if (raw.length() >= 16) {
            // yyyy-MM-dd HH:mm -> dd/MM HH:mm
            String dia = raw.substring(8, 10) + "/" + raw.substring(5, 7);
            String hora = raw.substring(11, 16);
            return dia + " " + hora;
        }
        if (raw.length() >= 10) {
            return raw.substring(8, 10) + "/" + raw.substring(5, 7) + "/" + raw.substring(0, 4);
        }
        return raw;
    }

    private void styleTree(JTree tree) {
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setRowHeight(28);
        tree.setFont(UiTheme.BODY);
        tree.setBackground(UiTheme.SURFACE);
        tree.setForeground(UiTheme.INK);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer(new DefaultTreeCellRenderer() {
            @Override
            public Component getTreeCellRendererComponent(
                    JTree t, Object value, boolean sel, boolean expanded,
                    boolean leaf, int row, boolean hasFocus) {
                JLabel label = (JLabel) super.getTreeCellRendererComponent(
                        t, value, sel, expanded, leaf, row, hasFocus);
                label.setOpaque(true);
                label.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
                Object uo = value instanceof DefaultMutableTreeNode
                        ? ((DefaultMutableTreeNode) value).getUserObject() : value;
                if (uo instanceof CajaResumen) {
                    label.setFont(UiTheme.BODY_BOLD);
                    label.setIcon(null);
                } else {
                    label.setFont(UiTheme.BODY.deriveFont(Font.PLAIN));
                    label.setIcon(null);
                }
                if (sel) {
                    label.setBackground(UiTheme.ACCENT);
                    label.setForeground(Color.WHITE);
                } else {
                    label.setBackground(UiTheme.SURFACE);
                    label.setForeground(UiTheme.INK);
                }
                return label;
            }
        });
    }

    private static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.SMALL_BOLD);
        l.setForeground(UiTheme.MUTED);
        return l;
    }

    private static void styleSpinner(JSpinner spinner) {
        UiTheme.styleSpinner(spinner);
        spinner.setPreferredSize(new Dimension(118, 36));
    }

    private static void styleField(JTextField f) {
        UiTheme.styleField(f);
        f.setPreferredSize(new Dimension(90, 36));
    }

    private JButton chip(String text, Runnable action) {
        JButton b = UiTheme.navButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    private static JButton primaryButton(String text) {
        return UiTheme.primaryButton(text);
    }

    private static JButton secondaryButton(String text) {
        return UiTheme.secondaryButton(text);
    }

    private static final class CajaResumen {
        int id;
        String vendedor = "";
        String fechaApertura;
        String fechaCierre;
        String estado = "";
        double ventas;
        double costo;
        double efectivo;
        double tarjeta;
        double transferencia;
        List<VentaLinea> lineas = new ArrayList<>();

        @Override
        public String toString() {
            double gan = ventas - costo;
            String cierre = (fechaCierre == null || fechaCierre.isBlank())
                    ? "Abierta" : fmtFechaHora(fechaCierre);
            if (id < 0) {
                return String.format("Sin caja · %s · Ventas $%s · Efe $%s · Tar $%s · Trf $%s · Gan $%s",
                        vendedor, money(ventas), money(efectivo), money(tarjeta), money(transferencia), money(gan));
            }
            return String.format("Caja #%d · %s · %s → %s · %s · Ventas $%s · Efe $%s · Tar $%s · Trf $%s · Gan $%s",
                    id,
                    vendedor,
                    fmtFechaHora(fechaApertura),
                    cierre,
                    estado == null ? "" : estado,
                    money(ventas),
                    money(efectivo),
                    money(tarjeta),
                    money(transferencia),
                    money(gan));
        }
    }

    private static final class VentaLinea {
        final String hora;
        final String producto;
        final String tipo;
        final int cantidad;
        final double subtotal;
        final double costoTotal;
        final String formaPago;

        VentaLinea(String hora, String producto, String tipo, int cantidad,
                   double subtotal, double costoTotal, String formaPago) {
            this.hora = hora == null ? "" : hora;
            this.producto = producto == null ? "" : producto;
            this.tipo = tipo == null || tipo.isBlank() ? "Otro" : tipo;
            this.cantidad = cantidad;
            this.subtotal = subtotal;
            this.costoTotal = costoTotal;
            this.formaPago = formaPago == null || formaPago.isBlank() ? "EFECTIVO" : formaPago;
        }

        @Override
        public String toString() {
            if (cantidad <= 0 && (producto.startsWith("Sin ventas") || "—".equals(hora))) {
                return "  " + producto;
            }
            return String.format("  %s  %s  x%d  $%s  %s",
                    hora, producto, cantidad, money(subtotal), formaPago);
        }
    }
}
