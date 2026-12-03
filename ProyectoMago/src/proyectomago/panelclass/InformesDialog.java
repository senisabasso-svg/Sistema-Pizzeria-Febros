package proyectomago.panelclass;

import connectDatabase.conection;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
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
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerDateModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;

/**
 * Informes visuales: filtros por tipo/ganancia, KPIs y donuts.
 */
public class InformesDialog extends JDialog {

    private final DefaultTableModel model;
    private final JTable table;
    private final JSpinner spinDesde;
    private final JSpinner spinHasta;
    private final JComboBox<String> comboTipo = new JComboBox<>();
    private final JTextField txtGananciaMin = new JTextField(8);
    private final DonutChartPanel chartTipo = new DonutChartPanel();
    private final DonutChartPanel chartResultado = new DonutChartPanel();

    private final JLabel kpiVentas = new JLabel("$0");
    private final JLabel kpiEfectivo = new JLabel("$0");
    private final JLabel kpiTarjeta = new JLabel("$0");
    private final JLabel kpiTransferencia = new JLabel("$0");
    private final JLabel kpiCosto = new JLabel("$0");
    private final JLabel kpiGanancia = new JLabel("$0");
    private final JLabel kpiMargen = new JLabel("0%");
    private final JLabel lblHint = new JLabel(" ");
    /** Día SQL (yyyy-MM-dd) por fila visible de la tabla. */
    private final List<String> rowDayKeys = new ArrayList<>();

    private static final DateTimeFormatter SQL_DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SHOW_DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String[] TIPOS_BASE = {
        "Todos", "Pizza", "Empanada", "Bebida", "Extra", "Otro"
    };

    private double lastVentas;
    private double lastCosto;
    private double lastGanancia;

    public InformesDialog(JFrame owner) {
        super(owner, "Informes · ventas y ganancia", true);
        setSize(1100, 820);
        setMinimumSize(new Dimension(960, 700));
        setLocationRelativeTo(owner);
        getContentPane().setBackground(UiTheme.BG);
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        Calendar cal = Calendar.getInstance();
        Date hoy = cal.getTime();
        cal.add(Calendar.DAY_OF_MONTH, -6);
        Date hace7 = cal.getTime();

        spinDesde = new JSpinner(new SpinnerDateModel(hace7, null, null, Calendar.DAY_OF_MONTH));
        spinHasta = new JSpinner(new SpinnerDateModel(hoy, null, null, Calendar.DAY_OF_MONTH));
        spinDesde.setEditor(new JSpinner.DateEditor(spinDesde, "dd/MM/yyyy"));
        spinHasta.setEditor(new JSpinner.DateEditor(spinHasta, "dd/MM/yyyy"));

        model = new DefaultTableModel(
                new Object[]{"Fecha", "Ventas", "Efectivo", "Tarjeta", "Transf.", "Costo", "Ganancia", "Margen"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(model);
        styleTable(table);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                // Un clic abre el detalle del día.
                if (e.getClickCount() == 1) {
                    int row = table.rowAtPoint(e.getPoint());
                    if (row < 0) {
                        row = table.getSelectedRow();
                    }
                    if (row >= 0 && row < rowDayKeys.size()) {
                        table.setRowSelectionInterval(row, row);
                        abrirDetalleDia(rowDayKeys.get(row));
                    }
                }
            }
        });

        chartTipo.setTitle("Ventas por tipo");
        chartResultado.setTitle("Resultado del período");
        chartTipo.setPreferredSize(new Dimension(10, 190));
        chartResultado.setPreferredSize(new Dimension(10, 190));

        JPanel north = new JPanel(new BorderLayout(0, 10));
        north.setOpaque(false);
        north.add(buildFiltros(), BorderLayout.NORTH);
        north.add(buildKpis(), BorderLayout.SOUTH);

        JPanel charts = new JPanel(new GridLayout(1, 2, 12, 0));
        charts.setOpaque(false);
        charts.add(chartTipo);
        charts.add(chartResultado);
        charts.setPreferredSize(new Dimension(10, 200));
        charts.setMaximumSize(new Dimension(Integer.MAX_VALUE, 210));

        JPanel detail = new JPanel(new BorderLayout(0, 8));
        detail.setOpaque(false);
        detail.setMinimumSize(new Dimension(200, 220));
        JLabel detailTitle = new JLabel("Detalle diario · clic en un día para ver ventas");
        detailTitle.setFont(UiTheme.BODY_BOLD);
        detailTitle.setForeground(UiTheme.INK);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.SURFACE);
        scroll.setPreferredSize(new Dimension(10, 260));
        detail.add(detailTitle, BorderLayout.NORTH);
        detail.add(scroll, BorderLayout.CENTER);

        // Split para que la tabla de días siempre tenga espacio usable.
        javax.swing.JSplitPane split = new javax.swing.JSplitPane(
                javax.swing.JSplitPane.VERTICAL_SPLIT, charts, detail);
        split.setResizeWeight(0.35);
        split.setDividerLocation(210);
        split.setBorder(null);
        split.setOpaque(false);
        split.setContinuousLayout(true);

        add(north, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        cargarTiposCombo();
        buscar();
    }

    private JPanel buildFiltros() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.setBorder(UiTheme.cardBorder());
        panel.setBackground(UiTheme.SURFACE);

        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.anchor = GridBagConstraints.WEST;

        c.gridx = 0; c.gridy = 0;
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
        comboTipo.setPreferredSize(new Dimension(120, 32));
        row.add(comboTipo, c);

        c.gridx = 6;
        row.add(label("Ganancia mín."), c);
        c.gridx = 7;
        styleField(txtGananciaMin);
        txtGananciaMin.setToolTipText("Solo días con ganancia ≥ este monto (vacío = sin filtro)");
        row.add(txtGananciaMin, c);

        JButton btnBuscar = primaryButton("Aplicar");
        btnBuscar.addActionListener(e -> buscar());
        c.gridx = 8;
        row.add(btnBuscar, c);

        JPanel atajos = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        atajos.setOpaque(false);
        atajos.add(chip("Hoy", this::rangoHoy));
        atajos.add(chip("7 días", this::rango7Dias));
        atajos.add(chip("Este mes", this::rangoMes));
        atajos.add(chip("Todo", this::rangoTodo));

        panel.add(row, BorderLayout.NORTH);
        panel.add(atajos, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildKpis() {
        JPanel row = new JPanel(new GridLayout(1, 7, 8, 0));
        row.setOpaque(false);
        row.add(kpiCard("Ventas", kpiVentas, UiTheme.INK));
        row.add(kpiCard("Efectivo", kpiEfectivo, UiTheme.INK));
        row.add(kpiCard("Tarjeta", kpiTarjeta, UiTheme.ACCENT));
        row.add(kpiCard("Transf.", kpiTransferencia, UiTheme.ACCENT));
        row.add(kpiCard("Costo", kpiCosto, UiTheme.MUTED));
        row.add(kpiCard("Ganancia", kpiGanancia, UiTheme.SUCCESS));
        row.add(kpiCard("Margen", kpiMargen, UiTheme.ACCENT));
        return row;
    }

    private JPanel kpiCard(String title, JLabel valueLabel, Color valueColor) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBackground(UiTheme.SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                BorderFactory.createEmptyBorder(14, 16, 14, 16)
        ));
        JLabel t = new JLabel(title.toUpperCase());
        t.setFont(UiTheme.SMALL);
        t.setForeground(UiTheme.MUTED);
        valueLabel.setFont(new Font("Segoe UI Semibold", Font.BOLD, 24));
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
        JButton btnVista = secondaryButton("Vista para imprimir");
        JButton btnCerrar = secondaryButton("Cerrar");
        btnVista.addActionListener(e -> mostrarVistaImpresion());
        btnCerrar.addActionListener(e -> dispose());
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
        model.setRowCount(0);
        rowDayKeys.clear();
        Date desdeDate = (Date) spinDesde.getValue();
        Date hastaDate = (Date) spinHasta.getValue();
        if (desdeDate.after(hastaDate)) {
            JOptionPane.showMessageDialog(this, "La fecha «Desde» no puede ser posterior a «Hasta».");
            return;
        }

        LocalDate desde = toLocalDate(desdeDate);
        LocalDate hasta = toLocalDate(hastaDate);
        String tipoFiltro = String.valueOf(comboTipo.getSelectedItem());
        boolean filtrarTipo = tipoFiltro != null && !"Todos".equalsIgnoreCase(tipoFiltro);
        Double gananciaMin = parseMonto(txtGananciaMin.getText().trim());

        Map<String, double[]> porDia = new LinkedHashMap<>();
        Map<String, Double> porTipo = new LinkedHashMap<>();
        boolean hayDetalle = false;

        String sqlDetalle = "SELECT DATE(fecha) AS dia, tipo, "
                + "SUM(subtotal) AS ventas, SUM(costo_total) AS costo, "
                + "SUM(CASE WHEN upper(COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO')) = 'TARJETA' "
                + "THEN subtotal ELSE 0 END) AS tarjeta, "
                + "SUM(CASE WHEN upper(COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO')) = 'TRANSFERENCIA' "
                + "THEN subtotal ELSE 0 END) AS transferencia, "
                + "SUM(CASE WHEN upper(COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO')) "
                + "NOT IN ('TARJETA', 'TRANSFERENCIA') THEN subtotal ELSE 0 END) AS efectivo "
                + "FROM venta_detalle "
                + "WHERE DATE(fecha) >= ? AND DATE(fecha) <= ? "
                + (filtrarTipo ? "AND tipo = ? " : "")
                + "GROUP BY DATE(fecha), tipo "
                + "ORDER BY DATE(fecha) DESC";

        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sqlDetalle)) {
            ps.setString(1, desde.format(SQL_DAY));
            ps.setString(2, hasta.format(SQL_DAY));
            if (filtrarTipo) {
                ps.setString(3, tipoFiltro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hayDetalle = true;
                    String dia = normalizeDay(rs.getString("dia"));
                    String tipo = rs.getString("tipo");
                    if (tipo == null || tipo.isBlank()) {
                        tipo = "Otro";
                    }
                    double ventas = rs.getDouble("ventas");
                    double costo = rs.getDouble("costo");
                    double efectivo = rs.getDouble("efectivo");
                    double tarjeta = rs.getDouble("tarjeta");
                    double transferencia = rs.getDouble("transferencia");
                    double[] acc = porDia.computeIfAbsent(dia, k -> new double[5]);
                    acc[0] += ventas;
                    acc[1] += costo;
                    acc[2] += efectivo;
                    acc[3] += tarjeta;
                    acc[4] += transferencia;
                    porTipo.merge(tipo, ventas, Double::sum);
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al consultar detalle: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Fallback: ventas diarias históricas sin costo/tipo.
        if (!hayDetalle && !filtrarTipo) {
            String sqlInf = "SELECT DATE(fecha) AS dia, total, fecha FROM informes "
                    + "WHERE DATE(fecha) >= ? AND DATE(fecha) <= ? ORDER BY DATE(fecha) DESC";
            try (Connection connection = new conection().getConnection();
                 PreparedStatement ps = connection.prepareStatement(sqlInf)) {
                ps.setString(1, desde.format(SQL_DAY));
                ps.setString(2, hasta.format(SQL_DAY));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String dia = normalizeDay(rs.getString("dia"));
                        if (dia == null) {
                            String raw = rs.getString("fecha");
                            dia = raw != null && raw.length() >= 10 ? raw.substring(0, 10) : raw;
                        }
                        double total = rs.getDouble("total");
                        double[] acc = porDia.computeIfAbsent(dia, k -> new double[5]);
                        acc[0] += total;
                        acc[2] += total; // sin detalle: se asume efectivo
                    }
                }
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(this, "Error al consultar informes: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            lblHint.setText("Todavía no hay ventas con detalle. Procesá pedidos nuevos para ver tipo y ganancia.");
        } else if (!hayDetalle && filtrarTipo) {
            lblHint.setText("No hay ventas del tipo «" + tipoFiltro + "» en ese rango.");
        } else {
            lblHint.setText("Detalle diario · doble clic en un día · filtro tipo/ganancia aplicados.");
        }

        double sumVentas = 0;
        double sumCosto = 0;
        int dias = 0;

        List<String> diasOrden = new ArrayList<>(porDia.keySet());
        for (String diaSql : diasOrden) {
            double[] v = porDia.get(diaSql);
            double ventas = v[0];
            double costo = v[1];
            double efectivo = v.length > 2 ? v[2] : ventas;
            double tarjeta = v.length > 3 ? v[3] : 0;
            double transferencia = v.length > 4 ? v[4] : 0;
            double ganancia = ventas - costo;
            if (gananciaMin != null && ganancia < gananciaMin) {
                continue;
            }
            double margen = ventas > 0 ? (ganancia * 100.0 / ventas) : 0;
            LocalDate dia = LocalDate.parse(diaSql.substring(0, Math.min(10, diaSql.length())));
            model.addRow(new Object[]{
                dia.format(SHOW_DAY),
                "$" + money(ventas),
                "$" + money(efectivo),
                "$" + money(tarjeta),
                "$" + money(transferencia),
                "$" + money(costo),
                "$" + money(ganancia),
                Math.round(margen) + "%"
            });
            rowDayKeys.add(diaSql.substring(0, Math.min(10, diaSql.length())));
            sumVentas += ventas;
            sumCosto += costo;
            dias++;
        }

        lastVentas = sumVentas;
        lastCosto = sumCosto;
        lastGanancia = sumVentas - sumCosto;
        double margen = sumVentas > 0 ? (lastGanancia * 100.0 / sumVentas) : 0;

        double[] pagos = sumarPorFormaPago(desde, hasta, filtrarTipo ? tipoFiltro : null);
        kpiVentas.setText("$" + money(sumVentas));
        kpiEfectivo.setText("$" + money(pagos[0]));
        kpiTarjeta.setText("$" + money(pagos[1]));
        kpiTransferencia.setText("$" + money(pagos[2]));
        kpiCosto.setText("$" + money(sumCosto));
        kpiGanancia.setText("$" + money(lastGanancia));
        kpiGanancia.setForeground(lastGanancia >= 0 ? UiTheme.SUCCESS : UiTheme.ACCENT);
        kpiMargen.setText(Math.round(margen) + "%");

        List<DonutChartPanel.Slice> slicesTipo = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, Double> e : porTipo.entrySet()) {
            slicesTipo.add(new DonutChartPanel.Slice(e.getKey(), e.getValue(), DonutChartPanel.colorAt(i++)));
        }
        if (slicesTipo.isEmpty() && sumVentas > 0 && !filtrarTipo) {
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

        if (dias == 0 && (gananciaMin != null)) {
            lblHint.setText("Ningún día supera la ganancia mínima de $" + money(gananciaMin) + ".");
        } else if (dias == 0) {
            lblHint.setText("Sin movimientos en ese rango con los filtros actuales.");
        }
    }

    private void mostrarVistaImpresion() {
        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(this, "No hay datos para mostrar.");
            return;
        }

        String nombre = ComercioConfig.get().getNombreComercio();
        SimpleDateFormat show = new SimpleDateFormat("dd/MM/yyyy");
        String tipo = String.valueOf(comboTipo.getSelectedItem());
        StringBuilder sb = new StringBuilder();
        sb.append(nombre).append("\n");
        sb.append("INFORME DE VENTAS Y GANANCIA\n");
        sb.append("Desde: ").append(show.format((Date) spinDesde.getValue())).append("\n");
        sb.append("Hasta: ").append(show.format((Date) spinHasta.getValue())).append("\n");
        sb.append("Tipo: ").append(tipo).append("\n");
        sb.append("--------------------------------\n");
        sb.append(String.format("Ventas:    $%s\n", money(lastVentas)));
        sb.append(String.format("Costo:     $%s\n", money(lastCosto)));
        sb.append(String.format("Ganancia:  $%s\n", money(lastGanancia)));
        sb.append("--------------------------------\n");
        for (int i = 0; i < model.getRowCount(); i++) {
            sb.append(model.getValueAt(i, 0)).append("  ")
                    .append(model.getValueAt(i, 1))
                    .append(" efe ").append(model.getValueAt(i, 2))
                    .append(" tar ").append(model.getValueAt(i, 3))
                    .append(" trf ").append(model.getValueAt(i, 4))
                    .append("  gan ").append(model.getValueAt(i, 6)).append("  ")
                    .append(model.getValueAt(i, 7)).append("\n");
        }

        JTextArea area = new JTextArea(sb.toString(), 18, 40);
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

    private double[] sumarPorFormaPago(LocalDate desde, LocalDate hasta, String tipoFiltro) {
        double efectivo = 0;
        double tarjeta = 0;
        double transferencia = 0;
        String sql = "SELECT COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO') AS forma_pago, "
                + "SUM(subtotal) AS total FROM venta_detalle "
                + "WHERE DATE(fecha) >= ? AND DATE(fecha) <= ? "
                + (tipoFiltro != null ? "AND tipo = ? " : "")
                + "GROUP BY COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO')";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, desde.format(SQL_DAY));
            ps.setString(2, hasta.format(SQL_DAY));
            if (tipoFiltro != null) {
                ps.setString(3, tipoFiltro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String forma = rs.getString("forma_pago");
                    double total = rs.getDouble("total");
                    if ("TARJETA".equalsIgnoreCase(forma)) {
                        tarjeta += total;
                    } else if ("TRANSFERENCIA".equalsIgnoreCase(forma)) {
                        transferencia += total;
                    } else {
                        efectivo += total;
                    }
                }
            }
        } catch (SQLException e) {
            // ignore
        }
        return new double[]{efectivo, tarjeta, transferencia};
    }

    private void abrirDetalleDia(String diaSql) {
        if (diaSql == null || diaSql.isBlank()) {
            return;
        }
        DefaultTableModel det = new DefaultTableModel(
                new Object[]{"Hora", "Producto", "Tipo", "Cant.", "Subtotal", "Pago"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        double totEfe = 0;
        double totTar = 0;
        double totTrf = 0;
        String sql = "SELECT fecha, producto, COALESCE(tipo,'Otro') AS tipo, cantidad, subtotal, "
                + "COALESCE(NULLIF(trim(forma_pago), ''), 'EFECTIVO') AS forma_pago "
                + "FROM venta_detalle WHERE DATE(fecha) = ? ORDER BY fecha, id";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, diaSql);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String fecha = rs.getString("fecha");
                    String hora = fecha != null && fecha.length() >= 19 ? fecha.substring(11, 19) : "";
                    String pago = rs.getString("forma_pago");
                    double sub = rs.getDouble("subtotal");
                    if ("TARJETA".equalsIgnoreCase(pago)) {
                        totTar += sub;
                    } else if ("TRANSFERENCIA".equalsIgnoreCase(pago)) {
                        totTrf += sub;
                    } else {
                        totEfe += sub;
                    }
                    det.addRow(new Object[]{
                        hora,
                        rs.getString("producto"),
                        rs.getString("tipo"),
                        rs.getInt("cantidad"),
                        "$" + money(sub),
                        etiquetaPago(pago)
                    });
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, "Error al cargar detalle: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        JDialog dlg = new JDialog(this, "Ventas del " + diaSql, true);
        dlg.setSize(780, 520);
        dlg.setLocationRelativeTo(this);
        dlg.getContentPane().setBackground(UiTheme.BG);
        dlg.setLayout(new BorderLayout(10, 10));
        ((JPanel) dlg.getContentPane()).setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JLabel resumen = new JLabel(String.format(
                "<html><b>Total:</b> $%.0f &nbsp;&nbsp; <b>Efectivo:</b> $%.0f &nbsp;&nbsp; "
                        + "<b>Tarjeta:</b> $%.0f &nbsp;&nbsp; <b>Transf.:</b> $%.0f"
                        + "<br><span style='color:gray'>Detalle de ítems vendidos ese día</span></html>",
                totEfe + totTar + totTrf, totEfe, totTar, totTrf));
        resumen.setFont(UiTheme.BODY);
        resumen.setForeground(UiTheme.INK);

        JTable tDet = new JTable(det);
        styleTable(tDet);
        JScrollPane scroll = new JScrollPane(tDet);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.SURFACE);

        JButton cerrar = primaryButton("Cerrar");
        cerrar.addActionListener(e -> dlg.dispose());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.setOpaque(false);
        south.add(cerrar);

        dlg.add(resumen, BorderLayout.NORTH);
        dlg.add(scroll, BorderLayout.CENTER);
        dlg.add(south, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    private static String normalizeDay(String diaSql) {
        if (diaSql == null || diaSql.isBlank()) {
            return null;
        }
        return diaSql.substring(0, Math.min(10, diaSql.length()));
    }

    private static String etiquetaPago(String forma) {
        if ("TARJETA".equalsIgnoreCase(forma)) {
            return "Tarjeta";
        }
        if ("TRANSFERENCIA".equalsIgnoreCase(forma)) {
            return "Transferencia";
        }
        return "Efectivo";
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

    private static void styleTable(JTable table) {
        table.setFont(UiTheme.BODY);
        table.setRowHeight(30);
        table.setBackground(UiTheme.SURFACE);
        table.setForeground(UiTheme.INK);
        table.setGridColor(UiTheme.BORDER);
        table.setSelectionBackground(UiTheme.ACCENT_SOFT);
        table.setSelectionForeground(UiTheme.ACCENT);
        JTableHeader header = table.getTableHeader();
        header.setFont(UiTheme.BODY_BOLD);
        header.setBackground(UiTheme.SURFACE_ALT);
        header.setForeground(UiTheme.INK);
        DefaultTableCellRenderer right = new DefaultTableCellRenderer();
        right.setHorizontalAlignment(JLabel.RIGHT);
        int last = table.getColumnModel().getColumnCount() - 1;
        for (int col = 1; col <= last; col++) {
            table.getColumnModel().getColumn(col).setCellRenderer(right);
        }
    }

    private static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.BODY_BOLD);
        l.setForeground(UiTheme.INK);
        return l;
    }

    private static void styleSpinner(JSpinner spinner) {
        spinner.setFont(UiTheme.BODY);
        spinner.setPreferredSize(new Dimension(120, 32));
    }

    private static void styleField(JTextField f) {
        f.setFont(UiTheme.BODY);
        f.setBorder(UiTheme.fieldBorder());
        f.setBackground(UiTheme.SURFACE_ALT);
        f.setForeground(UiTheme.INK);
        f.setCaretColor(UiTheme.ACCENT);
        f.setPreferredSize(new Dimension(90, 32));
    }

    private JButton chip(String text, Runnable action) {
        JButton b = secondaryButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    private static JButton primaryButton(String text) {
        return UiTheme.primaryButton(text);
    }

    private static JButton secondaryButton(String text) {
        return UiTheme.secondaryButton(text);
    }
}
