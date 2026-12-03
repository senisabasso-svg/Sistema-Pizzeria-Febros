package proyectomago.panelclass;

import connectDatabase.conection;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Date;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

/**
 * Pantalla principal POS para pizzería chica: armar pedido, cobrar/imprimir, delivery e informe del día.
 */
public class PrincipalPanel extends JPanel {

    private static final int MAX_VENTAS = 8;

    private final List<VentaEnCurso> ventas = new ArrayList<>();
    private int ventaActiva = 0;
    private final DefaultListModel<Pedido> listModel = new DefaultListModel<>();
    private JPanel tabsBar;

    private final JComboBox<String> comboProducto = new JComboBox<>();
    private final JComboBox<String> comboNota = new JComboBox<>(new String[]{
        "Sin Aderezos", "Mayonesa", "Ketchup", "Mostaza", "Salsa golf", "Picante", "Extra queso"
    });
    private final JSpinner spinCantidad = new JSpinner(new SpinnerNumberModel(1, 1, 50, 1));
    private final JTextField txtPrecioUnitario = new JTextField();
    private final JTextField txtDireccion = new JTextField();
    private final JTextField txtNotaCliente = new JTextField();
    private final JComboBox<KeyValue> comboCliente = new JComboBox<>();
    private final JLabel lblClienteInfo = new JLabel("Sin cliente asociado");
    private final JLabel lblTotal = new JLabel("$0");
    private final JList<Pedido> listaUI = new JList<>(listModel);
    private final JLabel lblLogo = new JLabel();
    private final JLabel lblTituloComercio = new JLabel();

    private String precioSeleccionado = "0";
    private String nombreSeleccionado = "";
    private final ActionListener productoListener = e -> cargarPrecioProducto();
    /** Evita doble cobro por clicks rápidos. */
    private boolean cobrando = false;

    public PrincipalPanel() {
        setBackground(UiTheme.BG);
        setLayout(new BorderLayout(14, 14));
        setBorder(new EmptyBorder(12, 14, 14, 14));

        ventas.add(new VentaEnCurso());
        ventaActiva = 0;

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);

        aplicarBranding();
        refrescarPestanas();
        comboProducto.addActionListener(productoListener);
        comboCliente.addActionListener(e -> onClienteSeleccionado());
        cargarMenu();
        cargarClientes();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(UiTheme.SURFACE);
        header.setBorder(UiTheme.headerBorder());

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        brand.setOpaque(false);

        lblLogo.setPreferredSize(new Dimension(52, 52));
        lblLogo.setHorizontalAlignment(JLabel.CENTER);
        lblLogo.setOpaque(true);
        lblLogo.setBackground(UiTheme.ACCENT_SOFT);
        lblLogo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                new EmptyBorder(4, 4, 4, 4)
        ));
        lblTituloComercio.setFont(UiTheme.TITLE);
        lblTituloComercio.setForeground(UiTheme.INK);

        JPanel titles = new JPanel(new BorderLayout(0, 2));
        titles.setOpaque(false);
        JLabel subtitle = new JLabel("Punto de Venta · caja · pedidos · delivery");
        subtitle.setFont(UiTheme.SMALL);
        subtitle.setForeground(UiTheme.MUTED);
        titles.add(lblTituloComercio, BorderLayout.NORTH);
        titles.add(subtitle, BorderLayout.SOUTH);

        brand.add(lblLogo);
        brand.add(titles);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        JButton btnCaja = secondaryButton("Caja");
        JButton btnStock = secondaryButton("Stock");
        JButton btnClientes = secondaryButton("Clientes");
        JButton btnProductos = secondaryButton("Productos");
        JButton btnInforme = secondaryButton("Informes");
        JButton btnConfig = secondaryButton("Configuración");
        btnCaja.addActionListener(e -> abrirCaja());
        btnStock.addActionListener(e -> abrirStock());
        btnClientes.addActionListener(e -> abrirClientes());
        btnProductos.addActionListener(e -> abrirProductos());
        btnInforme.addActionListener(e -> abrirInformes());
        btnConfig.addActionListener(e -> abrirConfiguracion());
        actions.add(btnCaja);
        actions.add(btnStock);
        actions.add(btnClientes);
        actions.add(btnProductos);
        actions.add(btnInforme);
        actions.add(btnConfig);

        header.add(brand, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private void aplicarBranding() {
        ComercioConfig cfg = ComercioConfig.get();
        lblTituloComercio.setText(cfg.getNombreComercio());

        ImageIcon icon = loadLogo();
        if (icon != null) {
            lblLogo.setIcon(icon);
            lblLogo.setText("");
        } else {
            lblLogo.setIcon(null);
            lblLogo.setText("●");
            lblLogo.setFont(new Font("Segoe UI", Font.BOLD, 26));
            lblLogo.setForeground(UiTheme.ACCENT);
            lblLogo.setHorizontalAlignment(JLabel.CENTER);
        }

        Window w = SwingUtilities.getWindowAncestor(this);
        if (w instanceof JFrame) {
            ((JFrame) w).setTitle(cfg.getNombreComercio() + " · Punto de Venta");
        }
    }

    private void abrirConfiguracion() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        ConfiguracionDialog dialog = new ConfiguracionDialog(frame, this::aplicarBranding);
        dialog.setVisible(true);
    }

    private JPanel buildBody() {
        JPanel body = new JPanel(new BorderLayout(14, 0));
        body.setOpaque(false);
        body.add(buildLeftColumn(), BorderLayout.WEST);
        body.add(buildOrderColumn(), BorderLayout.CENTER);
        return body;
    }

    private JPanel buildLeftColumn() {
        JPanel left = new JPanel(new BorderLayout(0, 12));
        left.setOpaque(false);
        left.setPreferredSize(new Dimension(360, 0));

        left.add(buildAddProductCard(), BorderLayout.NORTH);
        left.add(buildClientCard(), BorderLayout.CENTER);
        return left;
    }

    private JPanel buildAddProductCard() {
        JPanel card = card("Agregar al pedido");
        card.setLayout(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(7, 4, 7, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;

        c.gridx = 0; c.gridy = 0; c.gridwidth = 2;
        card.add(fieldLabel("Producto"), c);
        c.gridy = 1;
        styleCombo(comboProducto);
        card.add(comboProducto, c);

        c.gridy = 2; c.gridwidth = 1; c.weightx = 0.55;
        card.add(fieldLabel("Nota / aderezo"), c);
        c.gridx = 1; c.weightx = 0.45;
        card.add(fieldLabel("Cant."), c);

        c.gridx = 0; c.gridy = 3; c.weightx = 0.55;
        styleCombo(comboNota);
        card.add(comboNota, c);
        c.gridx = 1; c.weightx = 0.45;
        spinCantidad.setFont(UiTheme.BODY);
        spinCantidad.setPreferredSize(new Dimension(10, 36));
        card.add(spinCantidad, c);

        c.gridx = 0; c.gridy = 4; c.gridwidth = 2; c.weightx = 1;
        card.add(fieldLabel("Precio unitario (editable)"), c);
        c.gridy = 5;
        styleField(txtPrecioUnitario);
        card.add(txtPrecioUnitario, c);

        c.gridy = 6;
        JButton btnAdd = primaryButton("+ Sumar al pedido");
        btnAdd.addActionListener(e -> agregarProducto());
        card.add(btnAdd, c);

        return card;
    }

    private JPanel buildClientCard() {
        JPanel card = card("Cliente / delivery");
        card.setLayout(new BorderLayout(0, 10));

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 2, 4, 2);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.gridx = 0;
        c.anchor = GridBagConstraints.NORTHWEST;

        int y = 0;
        c.gridy = y++;
        form.add(fieldLabel("Cliente (opcional)"), c);
        c.gridy = y++;
        styleCombo(comboCliente);
        comboCliente.setPreferredSize(new Dimension(10, 38));
        form.add(comboCliente, c);

        c.gridy = y++;
        lblClienteInfo.setFont(UiTheme.SMALL);
        lblClienteInfo.setForeground(UiTheme.MUTED);
        lblClienteInfo.setBorder(new EmptyBorder(2, 2, 6, 2));
        form.add(lblClienteInfo, c);

        JPanel clienteActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        clienteActions.setOpaque(false);
        JButton btnBuscar = secondaryButton("Buscar por cel/doc");
        JButton btnGestion = secondaryButton("Gestionar clientes");
        btnBuscar.addActionListener(e -> buscarClienteRapido());
        btnGestion.addActionListener(e -> abrirClientes());
        clienteActions.add(btnBuscar);
        clienteActions.add(btnGestion);
        c.gridy = y++;
        form.add(clienteActions, c);

        c.gridy = y++;
        form.add(fieldLabel("Dirección (vacío = retiro)"), c);
        c.gridy = y++;
        styleField(txtDireccion);
        form.add(txtDireccion, c);

        c.gridy = y++;
        form.add(fieldLabel("Nota para cocina / cliente"), c);
        c.gridy = y++;
        styleField(txtNotaCliente);
        form.add(txtNotaCliente, c);

        c.gridy = y++;
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        JLabel tip = new JLabel("<html>Tip: asociá un cliente solo si hace falta."
                + "<br>Usá «Ticket repartidor» en el pedido para imprimir la dirección.</html>");
        tip.setFont(UiTheme.SMALL);
        tip.setForeground(UiTheme.MUTED);
        tip.setBorder(new EmptyBorder(6, 2, 0, 2));
        form.add(tip, c);

        JScrollPane scroll = new JScrollPane(form);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildOrderColumn() {
        JPanel card = card("Ventas en curso");
        card.setLayout(new BorderLayout(0, 12));

        tabsBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        tabsBar.setOpaque(false);
        card.add(tabsBar, BorderLayout.NORTH);

        listaUI.setFont(UiTheme.MONO);
        listaUI.setBackground(UiTheme.SURFACE_ALT);
        listaUI.setForeground(UiTheme.INK);
        listaUI.setSelectionBackground(UiTheme.ACCENT_SOFT);
        listaUI.setSelectionForeground(UiTheme.ACCENT);
        listaUI.setFixedCellHeight(32);
        listaUI.setBorder(new EmptyBorder(6, 8, 6, 8));
        JScrollPane scroll = new JScrollPane(listaUI);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.SURFACE_ALT);
        card.add(scroll, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, 12));
        south.setOpaque(false);

        JPanel totalRow = new JPanel(new BorderLayout());
        totalRow.setBackground(UiTheme.SURFACE_ALT);
        totalRow.setBorder(BorderFactory.createCompoundBorder(
                new javax.swing.border.MatteBorder(0, 4, 0, 0, UiTheme.ACCENT),
                new EmptyBorder(12, 14, 12, 14)
        ));
        JLabel totalCaption = new JLabel("TOTAL A COBRAR");
        totalCaption.setFont(UiTheme.SMALL);
        totalCaption.setForeground(UiTheme.MUTED);
        lblTotal.setFont(UiTheme.TOTAL);
        lblTotal.setForeground(UiTheme.ACCENT);
        JPanel totalLeft = new JPanel(new BorderLayout());
        totalLeft.setOpaque(false);
        totalLeft.add(totalCaption, BorderLayout.NORTH);
        totalRow.add(totalLeft, BorderLayout.WEST);
        totalRow.add(lblTotal, BorderLayout.EAST);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        JButton btnQuitar = secondaryButton("Quitar ítem");
        JButton btnVaciar = secondaryButton("Vaciar");
        JButton btnPendiente = secondaryButton("Pasar a pendiente");
        JButton btnDelivery = secondaryButton("Ticket repartidor");
        JButton btnProcesar = primaryButton("Cobrar e imprimir");
        btnQuitar.addActionListener(e -> quitarSeleccionado());
        btnVaciar.addActionListener(e -> vaciarPedido());
        btnPendiente.addActionListener(e -> pasarAPendiente());
        btnDelivery.addActionListener(e -> imprimirRepartidor());
        btnProcesar.addActionListener(e -> procesarOrden());
        buttons.add(btnQuitar);
        buttons.add(btnVaciar);
        buttons.add(btnPendiente);
        buttons.add(btnDelivery);
        buttons.add(btnProcesar);

        south.add(totalRow, BorderLayout.NORTH);
        south.add(buttons, BorderLayout.SOUTH);
        card.add(south, BorderLayout.SOUTH);
        return card;
    }

    private void agregarProducto() {
        Object selected = comboProducto.getSelectedItem();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "No hay productos cargados. Usá «Productos» para crear el menú.");
            return;
        }

        try {
            spinCantidad.commitEdit();
        } catch (Exception ignored) {
            // Se mantiene el valor anterior del modelo.
        }

        String precioTxt = txtPrecioUnitario.getText().trim().replace(",", ".").replace("$", "");
        if (!precioTxt.matches("\\d+(\\.\\d+)?")) {
            JOptionPane.showMessageDialog(this, "El precio unitario debe ser un número válido.");
            return;
        }
        double precioNum = Double.parseDouble(precioTxt);
        if (precioNum <= 0) {
            JOptionPane.showMessageDialog(this, "El precio unitario debe ser mayor a 0.");
            return;
        }

        int cantidad = (Integer) spinCantidad.getValue();
        if (cantidad < 1) {
            JOptionPane.showMessageDialog(this, "La cantidad debe ser al menos 1.");
            return;
        }
        String nota = String.valueOf(comboNota.getSelectedItem());
        Pedido pedido = new Pedido(selected.toString(), precioTxt, nota, cantidad);
        itemsActivos().add(pedido);
        listModel.addElement(pedido);
        actualizarTotal();
        refrescarPestanas();
        spinCantidad.setValue(1);
    }

    private void quitarSeleccionado() {
        int index = listaUI.getSelectedIndex();
        if (index < 0) {
            JOptionPane.showMessageDialog(this, "Seleccioná un ítem del pedido.");
            return;
        }
        itemsActivos().remove(index);
        listModel.remove(index);
        actualizarTotal();
        refrescarPestanas();
    }

    private void vaciarPedido() {
        if (itemsActivos().isEmpty()) {
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "¿Vaciar el pedido actual?", "Confirmar",
                JOptionPane.YES_NO_OPTION);
        if (ok == JOptionPane.YES_OPTION) {
            itemsActivos().clear();
            refrescarListaActiva();
            refrescarPestanas();
        }
    }

    private void actualizarTotal() {
        double total = 0;
        for (Pedido p : itemsActivos()) {
            total += p.getSubtotal();
        }
        lblTotal.setText("$" + String.format("%.0f", total));
    }

    private double getTotalPedido() {
        double total = 0;
        for (Pedido p : itemsActivos()) {
            total += p.getSubtotal();
        }
        return total;
    }

    private void procesarOrden() {
        if (cobrando) {
            return;
        }
        if (itemsActivos().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Agregá al menos un producto al pedido.");
            return;
        }
        if (!CajaService.hayCajaAbierta()) {
            JOptionPane.showMessageDialog(this,
                    "No podés cobrar sin caja abierta.\nAbrí la caja desde el botón «Caja» e intentá de nuevo.",
                    "Caja cerrada", JOptionPane.WARNING_MESSAGE);
            return;
        }

        double total = CajaService.round2(getTotalPedido());
        if (total <= 0) {
            JOptionPane.showMessageDialog(this, "El total del pedido debe ser mayor a 0.");
            return;
        }

        // El ticket se arma con la misma lista que se persiste (misma fuente de verdad).
        String direccion = txtDireccion.getText().trim();
        String nota = txtNotaCliente.getText().trim();
        ClienteVenta cliente = getClienteSeleccionado();
        String ticket = TicketPrinter.buildSaleTicket(new ArrayList<>(itemsActivos()), direccion, nota, cliente);
        double totalTicket = totalDesdeTextoTicket(ticket);
        if (Math.abs(totalTicket - total) > 0.009) {
            JOptionPane.showMessageDialog(this,
                    "Inconsistencia de totales (pedido $" + String.format("%.2f", total)
                            + " vs ticket $" + String.format("%.2f", totalTicket)
                            + "). No se cobró. Revisá el pedido.",
                    "Error de total", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String formaPago = elegirFormaPago();
        if (formaPago == null) {
            return;
        }

        cobrando = true;
        try {
            // Guardar venta SIEMPRE antes de imprimir; si falla DB no se da por cobrada.
            boolean guardado = registrarVenta(total, formaPago);
            TicketPrinter.PrintResult result = TicketPrinter.printCopies(ticket, 1);

            if (!result.printed) {
                mostrarVistaPrevia("Vista previa del ticket", result.ticketText);
            }

            String msg = (guardado
                    ? ("Venta " + etiquetaFormaPago(formaPago) + " registrada. ")
                    : "No se pudo guardar la venta. ")
                    + result.message;
            JOptionPane.showMessageDialog(this, msg, "Pedido procesado",
                    guardado ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);

            if (guardado) {
                txtDireccion.setText("");
                txtNotaCliente.setText("");
                if (comboCliente.getItemCount() > 0) {
                    comboCliente.setSelectedIndex(0);
                }
                onClienteSeleccionado();
                cerrarVentaCobrada();
            }
        } finally {
            cobrando = false;
        }
    }



    private List<Pedido> itemsActivos() {
        return ventas.get(ventaActiva).getItems();
    }

    private VentaEnCurso ventaActual() {
        return ventas.get(ventaActiva);
    }

    private void guardarContextoActivo() {
        VentaEnCurso v = ventaActual();
        v.setDireccion(txtDireccion.getText());
        v.setNotaCliente(txtNotaCliente.getText());
        Object sel = comboCliente.getSelectedItem();
        if (sel instanceof KeyValue) {
            int id = ((KeyValue) sel).getKey();
            v.setClienteId(id > 0 ? id : null);
        } else {
            v.setClienteId(null);
        }
    }

    private void restaurarContextoActivo() {
        VentaEnCurso v = ventaActual();
        txtDireccion.setText(v.getDireccion());
        txtNotaCliente.setText(v.getNotaCliente());
        Integer cid = v.getClienteId();
        if (cid == null || cid <= 0) {
            if (comboCliente.getItemCount() > 0) {
                comboCliente.setSelectedIndex(0);
            }
        } else {
            for (int i = 0; i < comboCliente.getItemCount(); i++) {
                KeyValue kv = comboCliente.getItemAt(i);
                if (kv != null && kv.getKey() == cid) {
                    comboCliente.setSelectedIndex(i);
                    break;
                }
            }
        }
        onClienteSeleccionado();
    }

    private void refrescarListaActiva() {
        listModel.clear();
        for (Pedido p : itemsActivos()) {
            listModel.addElement(p);
        }
        actualizarTotal();
    }

    private void refrescarPestanas() {
        if (tabsBar == null) {
            return;
        }
        tabsBar.removeAll();
        for (int i = 0; i < ventas.size(); i++) {
            final int idx = i;
            VentaEnCurso v = ventas.get(i);
            boolean activa = i == ventaActiva;
            JButton tab = activa ? primaryButton(v.tabLabel()) : secondaryButton(v.tabLabel());
            tab.setToolTipText(v.resumenCorto());
            tab.addActionListener(e -> seleccionarVenta(idx));
            tabsBar.add(tab);
            if (ventas.size() > 1) {
                JButton close = secondaryButton("×");
                close.setMargin(new Insets(2, 6, 2, 6));
                close.setToolTipText("Cerrar esta venta");
                close.addActionListener(e -> cerrarPestaña(idx));
                tabsBar.add(close);
            }
        }
        JButton btnNueva = secondaryButton("+");
        btnNueva.setToolTipText("Nueva venta");
        btnNueva.addActionListener(e -> nuevaVentaVacia());
        tabsBar.add(Box.createHorizontalStrut(6));
        tabsBar.add(btnNueva);
        tabsBar.revalidate();
        tabsBar.repaint();
    }

    private void seleccionarVenta(int idx) {
        if (idx < 0 || idx >= ventas.size() || idx == ventaActiva) {
            return;
        }
        guardarContextoActivo();
        ventaActiva = idx;
        restaurarContextoActivo();
        refrescarListaActiva();
        refrescarPestanas();
    }

    private void pasarAPendiente() {
        if (itemsActivos().isEmpty()) {
            JOptionPane.showMessageDialog(this, "La venta actual está vacía.");
            return;
        }
        if (ventas.size() >= MAX_VENTAS) {
            JOptionPane.showMessageDialog(this,
                    "Máximo " + MAX_VENTAS + " ventas en curso. Cobrálas o cerrá alguna pestaña.");
            return;
        }
        guardarContextoActivo();
        ventas.add(new VentaEnCurso());
        ventaActiva = ventas.size() - 1;
        txtDireccion.setText("");
        txtNotaCliente.setText("");
        if (comboCliente.getItemCount() > 0) {
            comboCliente.setSelectedIndex(0);
        }
        onClienteSeleccionado();
        refrescarListaActiva();
        refrescarPestanas();
    }

    private void nuevaVentaVacia() {
        if (ventas.size() >= MAX_VENTAS) {
            JOptionPane.showMessageDialog(this, "Máximo " + MAX_VENTAS + " ventas en curso.");
            return;
        }
        if (itemsActivos().isEmpty()
                && txtDireccion.getText().isBlank()
                && txtNotaCliente.getText().isBlank()) {
            refrescarPestanas();
            return;
        }
        guardarContextoActivo();
        ventas.add(new VentaEnCurso());
        ventaActiva = ventas.size() - 1;
        txtDireccion.setText("");
        txtNotaCliente.setText("");
        if (comboCliente.getItemCount() > 0) {
            comboCliente.setSelectedIndex(0);
        }
        onClienteSeleccionado();
        refrescarListaActiva();
        refrescarPestanas();
    }

    private void cerrarPestaña(int idx) {
        if (idx < 0 || idx >= ventas.size()) {
            return;
        }
        if (idx == ventaActiva) {
            guardarContextoActivo();
        }
        VentaEnCurso v = ventas.get(idx);
        if (!v.isEmpty()) {
            int ok = JOptionPane.showConfirmDialog(this,
                    "¿Cerrar y descartar «" + v.tabLabel() + "»?",
                    "Cerrar venta", JOptionPane.YES_NO_OPTION);
            if (ok != JOptionPane.YES_OPTION) {
                return;
            }
        }
        if (ventas.size() == 1) {
            v.getItems().clear();
            v.setDireccion("");
            v.setNotaCliente("");
            v.setClienteId(null);
            txtDireccion.setText("");
            txtNotaCliente.setText("");
            if (comboCliente.getItemCount() > 0) {
                comboCliente.setSelectedIndex(0);
            }
            onClienteSeleccionado();
            refrescarListaActiva();
            refrescarPestanas();
            return;
        }
        ventas.remove(idx);
        if (ventaActiva >= ventas.size()) {
            ventaActiva = ventas.size() - 1;
        } else if (idx < ventaActiva) {
            ventaActiva--;
        } else if (idx == ventaActiva) {
            ventaActiva = Math.min(ventaActiva, ventas.size() - 1);
        }
        restaurarContextoActivo();
        refrescarListaActiva();
        refrescarPestanas();
    }

    private void cerrarVentaCobrada() {
        if (ventas.size() == 1) {
            itemsActivos().clear();
            ventaActual().setDireccion("");
            ventaActual().setNotaCliente("");
            ventaActual().setClienteId(null);
            refrescarListaActiva();
            refrescarPestanas();
            return;
        }
        ventas.remove(ventaActiva);
        if (ventaActiva >= ventas.size()) {
            ventaActiva = ventas.size() - 1;
        }
        restaurarContextoActivo();
        refrescarListaActiva();
        refrescarPestanas();
    }

    public int countPendientesConItems() {
        int n = 0;
        for (VentaEnCurso v : ventas) {
            if (!v.isEmpty()) {
                n++;
            }
        }
        return n;
    }

    public boolean resolverPendientesParaCierre(Component parent) {
        while (countPendientesConItems() > 0) {
            List<VentaEnCurso> pendientes = new ArrayList<>();
            for (VentaEnCurso v : ventas) {
                if (!v.isEmpty()) {
                    pendientes.add(v);
                }
            }
            StringBuilder sb = new StringBuilder();
            sb.append("Hay ").append(pendientes.size()).append(" venta(s) pendiente(s):\n\n");
            for (VentaEnCurso v : pendientes) {
                sb.append("• ").append(v.resumenCorto()).append("\n");
            }
            sb.append("\nDebés cobrarlas o eliminarlas antes de cerrar la caja.");
            Object[] opts = {"Cobrar la primera", "Eliminar todas", "Cancelar cierre"};
            int sel = JOptionPane.showOptionDialog(parent, sb.toString(), "Ventas pendientes",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, opts, opts[0]);
            if (sel == 2 || sel == JOptionPane.CLOSED_OPTION) {
                return false;
            }
            if (sel == 1) {
                ventas.removeIf(v -> !v.isEmpty());
                if (ventas.isEmpty()) {
                    ventas.add(new VentaEnCurso());
                }
                ventaActiva = 0;
                restaurarContextoActivo();
                refrescarListaActiva();
                refrescarPestanas();
                return true;
            }
            VentaEnCurso primera = pendientes.get(0);
            int idx = ventas.indexOf(primera);
            seleccionarVenta(idx);
            if (!cobrarVentaActivaDesde(parent)) {
                return false;
            }
        }
        return true;
    }

    public boolean cobrarVentaActivaDesde(Component parent) {
        if (itemsActivos().isEmpty()) {
            return true;
        }
        if (!CajaService.hayCajaAbierta()) {
            JOptionPane.showMessageDialog(parent,
                    "No podés cobrar sin caja abierta.",
                    "Caja cerrada", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        String formaPago = elegirFormaPago();
        if (formaPago == null) {
            return false;
        }
        double total = CajaService.round2(getTotalPedido());
        if (total <= 0) {
            JOptionPane.showMessageDialog(parent, "El total del pedido debe ser mayor a 0.");
            return false;
        }
        String direccion = txtDireccion.getText().trim();
        String nota = txtNotaCliente.getText().trim();
        ClienteVenta cliente = getClienteSeleccionado();
        String ticket = TicketPrinter.buildSaleTicket(new ArrayList<>(itemsActivos()), direccion, nota, cliente);
        boolean guardado = registrarVenta(total, formaPago);
        TicketPrinter.PrintResult result = TicketPrinter.printCopies(ticket, 1);
        String msg = (guardado
                ? ("Venta " + etiquetaFormaPago(formaPago) + " registrada. ")
                : "No se pudo guardar la venta. ")
                + result.message;
        JOptionPane.showMessageDialog(parent, msg, "Pedido procesado",
                guardado ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        if (!guardado) {
            return false;
        }
        txtDireccion.setText("");
        txtNotaCliente.setText("");
        if (comboCliente.getItemCount() > 0) {
            comboCliente.setSelectedIndex(0);
        }
        onClienteSeleccionado();
        cerrarVentaCobrada();
        return true;
    }


    /** @return EFECTIVO, TARJETA, TRANSFERENCIA o null si canceló. */
    private String elegirFormaPago() {
        Object[] opciones = {"Efectivo", "Tarjeta", "Transferencia"};
        int sel = JOptionPane.showOptionDialog(
                this,
                "¿Cómo pagó el cliente?",
                "Forma de pago",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE,
                null,
                opciones,
                opciones[0]);
        if (sel == 0) {
            return "EFECTIVO";
        }
        if (sel == 1) {
            return "TARJETA";
        }
        if (sel == 2) {
            return "TRANSFERENCIA";
        }
        return null;
    }

    private static String etiquetaFormaPago(String formaPago) {
        if ("TARJETA".equals(formaPago)) {
            return "con tarjeta";
        }
        if ("TRANSFERENCIA".equals(formaPago)) {
            return "por transferencia";
        }
        return "en efectivo";
    }

    /** Extrae el importe de la línea TOTAL del ticket para validar coherencia. */
    private static double totalDesdeTextoTicket(String ticket) {
        if (ticket == null) {
            return -1;
        }
        for (String line : ticket.split("\n")) {
            String t = line.trim();
            if (t.startsWith("TOTAL")) {
                String num = t.replace("TOTAL $:", "").replace("TOTAL $", "")
                        .replace("TOTAL:", "").replace("$", "").trim();
                try {
                    return Double.parseDouble(num.replace(",", "."));
                } catch (NumberFormatException e) {
                    return -1;
                }
            }
        }
        return -1;
    }

    private void imprimirRepartidor() {
        if (itemsActivos().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Agregá productos al pedido antes de imprimir el ticket repartidor.");
            return;
        }

        guardarContextoActivo();

        String direccion = txtDireccion.getText().trim();
        if (direccion.isEmpty()) {
            int opcion = JOptionPane.showConfirmDialog(this,
                    "No hay dirección. ¿Imprimir igual (retiro / sin dirección)?",
                    "Ticket repartidor", JOptionPane.YES_NO_OPTION);
            if (opcion != JOptionPane.YES_OPTION) {
                return;
            }
        }

        // Misma base que el ticket de venta; la nota es opcional.
        String notaBase = txtNotaCliente.getText().trim();
        String nota = (String) JOptionPane.showInputDialog(
                this,
                "Nota para el ticket repartidor (opcional):",
                "Ticket repartidor",
                JOptionPane.QUESTION_MESSAGE,
                null,
                null,
                notaBase);
        if (nota == null) {
            return; // canceló
        }
        nota = nota.trim();

        ClienteVenta cliente = getClienteSeleccionado();
        String ticket = TicketPrinter.buildDeliveryTicket(
                new ArrayList<>(itemsActivos()), direccion, nota, cliente);
        TicketPrinter.PrintResult result = TicketPrinter.printCopies(ticket, 1);
        if (!result.printed) {
            mostrarVistaPrevia("Ticket repartidor", result.ticketText);
        }
        JOptionPane.showMessageDialog(this, result.message);
    }

    private boolean registrarVenta(double total) {
        return registrarVenta(total, "EFECTIVO");
    }

    private boolean registrarVenta(double total, String formaPago) {
        Date ahoraDate = new Date();
        String ahora = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(ahoraDate);
        String dia = new SimpleDateFormat("yyyy-MM-dd").format(ahoraDate);
        ClienteVenta cliente = getClienteSeleccionado();
        if (formaPago == null || formaPago.isBlank()) {
            formaPago = "EFECTIVO";
        } else {
            formaPago = formaPago.trim().toUpperCase();
        }

        String sqlMeta = "SELECT COALESCE(tipo, 'Otro') AS tipo, COALESCE(costo, 0) AS costo "
                + "FROM menuPrecios WHERE nombre = ? LIMIT 1";
        String sqlIns = "INSERT INTO venta_detalle "
                + "(fecha, producto, tipo, cantidad, precio_unit, costo_unit, subtotal, costo_total, "
                + "cliente_id, cliente_celular, cliente_documento, forma_pago) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String sqlUpdInf = "UPDATE informes SET total = total + ? WHERE DATE(fecha) = ?";
        String sqlInsInf = "INSERT INTO informes (fecha, fechaActivo, total) VALUES (?, ?, ?)";

        try (Connection connection = new conection().getConnection()) {
            connection.setAutoCommit(false);
            try {
                // 1) Informe diario (una sola fila por día, suma atómica)
                try (PreparedStatement up = connection.prepareStatement(sqlUpdInf)) {
                    up.setDouble(1, total);
                    up.setString(2, dia);
                    int updated = up.executeUpdate();
                    if (updated == 0) {
                        try (PreparedStatement ins = connection.prepareStatement(sqlInsInf)) {
                            ins.setString(1, ahora);
                            ins.setString(2, ahora);
                            ins.setDouble(3, total);
                            ins.executeUpdate();
                        }
                    }
                }

                // 2) Detalle línea a línea (misma transacción)
                double sumaLineas = 0;
                for (Pedido p : itemsActivos()) {
                    String tipo = "Otro";
                    double costoUnit = 0;
                    try (PreparedStatement meta = connection.prepareStatement(sqlMeta)) {
                        meta.setString(1, p.getNombreProd());
                        try (ResultSet rs = meta.executeQuery()) {
                            if (rs.next()) {
                                tipo = rs.getString("tipo");
                                if (tipo == null || tipo.isBlank()) {
                                    tipo = "Otro";
                                }
                                costoUnit = rs.getDouble("costo");
                            }
                        }
                    }
                    double precioUnit = p.getPrecioUnitario();
                    double subtotal = CajaService.round2(p.getSubtotal());
                    sumaLineas = CajaService.round2(sumaLineas + subtotal);
                    double costoTotal = costoUnit * p.getCantidad();
                    try (PreparedStatement ins = connection.prepareStatement(sqlIns)) {
                        ins.setString(1, ahora);
                        ins.setString(2, p.getNombreProd());
                        ins.setString(3, tipo);
                        ins.setInt(4, p.getCantidad());
                        ins.setDouble(5, precioUnit);
                        ins.setDouble(6, costoUnit);
                        ins.setDouble(7, subtotal);
                        ins.setDouble(8, costoTotal);
                        if (cliente != null) {
                            ins.setInt(9, cliente.id);
                            ins.setString(10, cliente.celular);
                            ins.setString(11, cliente.documento);
                        } else {
                            ins.setObject(9, null);
                            ins.setString(10, null);
                            ins.setString(11, null);
                        }
                        ins.setString(12, formaPago);
                        ins.executeUpdate();
                    }
                }

                if (Math.abs(sumaLineas - total) > 0.009) {
                    throw new SQLException("Suma de líneas (" + sumaLineas + ") != total (" + total + ")");
                }

                connection.commit();
                return true;
            } catch (Exception ex) {
                try {
                    connection.rollback();
                } catch (SQLException ignored) {
                }
                System.out.println("Error al registrar venta (rollback): " + ex.getMessage());
                return false;
            } finally {
                try {
                    connection.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            System.out.println("Error de conexión al registrar venta: " + e.getMessage());
            return false;
        }
    }

    private void cargarClientes() {
        Integer selectedId = null;
        KeyValue current = (KeyValue) comboCliente.getSelectedItem();
        if (current != null && current.getKey() != null && current.getKey() > 0) {
            selectedId = current.getKey();
        }

        comboCliente.removeAllItems();
        comboCliente.addItem(new KeyValue(0, "Sin cliente"));
        String sql = "SELECT id, nombre, celular, documento FROM clientes "
                + "ORDER BY nombre COLLATE NOCASE, id DESC";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int id = rs.getInt("id");
                String nombre = rs.getString("nombre");
                String celular = rs.getString("celular");
                String documento = rs.getString("documento");
                String label;
                if (nombre != null && !nombre.isBlank()) {
                    label = nombre + " · " + celular + " · CI " + documento;
                } else {
                    label = celular + " · CI " + documento;
                }
                comboCliente.addItem(new KeyValue(id, label));
            }
        } catch (SQLException e) {
            System.out.println("Error al cargar clientes: " + e.getMessage());
        }

        if (selectedId != null) {
            for (int i = 0; i < comboCliente.getItemCount(); i++) {
                KeyValue kv = comboCliente.getItemAt(i);
                if (selectedId.equals(kv.getKey())) {
                    comboCliente.setSelectedIndex(i);
                    break;
                }
            }
        } else if (comboCliente.getItemCount() > 0) {
            comboCliente.setSelectedIndex(0);
        }
        onClienteSeleccionado();
    }

    private void onClienteSeleccionado() {
        ClienteVenta c = getClienteSeleccionado();
        if (c == null) {
            lblClienteInfo.setText("Sin cliente asociado a esta venta");
            guardarContextoActivo();
            return;
        }
        String quien = c.nombre.isBlank() ? ("#" + c.id) : c.nombre;
        lblClienteInfo.setText("Asociado a esta venta: " + quien
                + "  ·  Cel: " + c.celular + "  ·  Doc: " + c.documento);
        if (txtDireccion.getText().isBlank() && c.direccion != null && !c.direccion.isBlank()) {
            txtDireccion.setText(c.direccion);
        }
        // Persistir cliente/dirección en la pestaña activa (ventas pendientes).
        guardarContextoActivo();
    }

    private ClienteVenta getClienteSeleccionado() {
        KeyValue kv = (KeyValue) comboCliente.getSelectedItem();
        if (kv == null || kv.getKey() == null || kv.getKey() <= 0) {
            return null;
        }
        String sql = "SELECT id, nombre, celular, documento, direccion FROM clientes WHERE id = ?";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, kv.getKey());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new ClienteVenta(
                        rs.getInt("id"),
                        nullToEmpty(rs.getString("nombre")),
                        nullToEmpty(rs.getString("celular")),
                        nullToEmpty(rs.getString("documento")),
                        nullToEmpty(rs.getString("direccion"))
                );
            }
        } catch (SQLException e) {
            return null;
        }
    }

    private void buscarClienteRapido() {
        String q = JOptionPane.showInputDialog(this,
                "Buscar por celular o documento:", "Buscar cliente", JOptionPane.QUESTION_MESSAGE);
        if (q == null) {
            return;
        }
        q = q.trim();
        if (q.isEmpty()) {
            return;
        }
        String sql = "SELECT id FROM clientes WHERE celular LIKE ? OR documento LIKE ? "
                + "ORDER BY id DESC LIMIT 1";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            String like = "%" + q + "%";
            ps.setString(1, like);
            ps.setString(2, like);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    int crear = JOptionPane.showConfirmDialog(this,
                            "No se encontró. ¿Abrir gestión de clientes para darlo de alta?",
                            "Sin resultados", JOptionPane.YES_NO_OPTION);
                    if (crear == JOptionPane.YES_OPTION) {
                        abrirClientes();
                    }
                    return;
                }
                int id = rs.getInt("id");
                for (int i = 0; i < comboCliente.getItemCount(); i++) {
                    if (id == comboCliente.getItemAt(i).getKey()) {
                        comboCliente.setSelectedIndex(i);
                        onClienteSeleccionado();
                        return;
                    }
                }
                cargarClientes();
                for (int i = 0; i < comboCliente.getItemCount(); i++) {
                    if (id == comboCliente.getItemAt(i).getKey()) {
                        comboCliente.setSelectedIndex(i);
                        onClienteSeleccionado();
                        return;
                    }
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error al buscar: " + e.getMessage());
        }
    }

    private void abrirClientes() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        ClientesDialog dialog = new ClientesDialog(frame, this::cargarClientes);
        dialog.setVisible(true);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** Datos mínimos del cliente asociado a la venta. */
    static final class ClienteVenta {
        final int id;
        final String nombre;
        final String celular;
        final String documento;
        final String direccion;

        ClienteVenta(int id, String nombre, String celular, String documento, String direccion) {
            this.id = id;
            this.nombre = nombre;
            this.celular = celular;
            this.documento = documento;
            this.direccion = direccion;
        }
    }

    private void abrirInformes() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        InformesDialog dialog = new InformesDialog(frame);
        dialog.setVisible(true);
    }

    private void abrirCaja() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        CajaDialog dialog = new CajaDialog(frame, this);
        dialog.setVisible(true);
    }

    private void abrirStock() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        StockDialog dialog = new StockDialog(frame);
        dialog.setVisible(true);
    }

    private void abrirProductos() {
        Window w = SwingUtilities.getWindowAncestor(this);
        JFrame frame = (w instanceof JFrame) ? (JFrame) w : null;
        ProductosDialog dialog = new ProductosDialog(frame, this::cargarMenu);
        dialog.setVisible(true);
    }

    private void cargarMenu() {
        // Evita que addItem dispare consultas anidadas mientras se recarga el combo.
        comboProducto.removeActionListener(productoListener);
        comboProducto.removeAllItems();
        String sql = "SELECT nombre, precio FROM menuPrecios ORDER BY nombre COLLATE NOCASE";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                comboProducto.addItem(rs.getString("nombre"));
            }
        } catch (SQLException e) {
            System.out.println("Error al cargar el menú: " + e.getMessage());
            JOptionPane.showMessageDialog(this, "No se pudo cargar el menú.\n" + e.getMessage(),
                    "Base de datos", JOptionPane.ERROR_MESSAGE);
        } finally {
            comboProducto.addActionListener(productoListener);
        }
        if (comboProducto.getItemCount() > 0) {
            comboProducto.setSelectedIndex(0);
            cargarPrecioProducto();
        } else {
            txtPrecioUnitario.setText("");
        }
    }

    private void cargarPrecioProducto() {
        Object selected = comboProducto.getSelectedItem();
        if (selected == null) {
            txtPrecioUnitario.setText("");
            return;
        }
        nombreSeleccionado = selected.toString();
        String sql = "SELECT precio FROM menuPrecios WHERE nombre = ?";
        try (Connection connection = new conection().getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, nombreSeleccionado);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int precio = (int) Math.round(rs.getDouble("precio"));
                    precioSeleccionado = String.valueOf(precio);
                    txtPrecioUnitario.setText(precioSeleccionado);
                } else {
                    txtPrecioUnitario.setText("");
                }
            }
        } catch (SQLException e) {
            System.out.println("Error al buscar precio: " + e.getMessage());
        }
    }

    private void mostrarVistaPrevia(String titulo, String texto) {
        JTextArea area = new JTextArea(texto, 18, 36);
        area.setFont(UiTheme.MONO);
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), titulo, JOptionPane.PLAIN_MESSAGE);
    }

    private ImageIcon loadLogo() {
        File logo = ComercioConfig.get().resolveLogoFile();
        if (logo != null && logo.exists()) {
            return scaleIcon(logo.getAbsolutePath(), 48, 48);
        }
        return null;
    }

    private ImageIcon scaleIcon(String path, int w, int h) {
        ImageIcon raw = new ImageIcon(path);
        return new ImageIcon(raw.getImage().getScaledInstance(w, h, java.awt.Image.SCALE_SMOOTH));
    }

    private static JPanel card(String title) {
        JPanel p = new JPanel();
        p.setBackground(UiTheme.SURFACE);
        // Top inset generoso: el TitledBorder pinta el título sobre el contenido
        // y con tipografía HEADING un padding chico lo solapa (cliente/delivery).
        p.setBorder(BorderFactory.createCompoundBorder(
                new javax.swing.border.MatteBorder(0, 3, 0, 0, UiTheme.ACCENT),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                        BorderFactory.createTitledBorder(
                                BorderFactory.createEmptyBorder(18, 14, 14, 14),
                                title,
                                javax.swing.border.TitledBorder.LEFT,
                                javax.swing.border.TitledBorder.TOP,
                                UiTheme.HEADING,
                                UiTheme.INK
                        )
                )
        ));
        return p;
    }

    private static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text.toUpperCase());
        l.setFont(UiTheme.SMALL);
        l.setForeground(UiTheme.MUTED);
        return l;
    }

    private static void styleField(JTextField f) {
        f.setFont(UiTheme.BODY);
        f.setBackground(UiTheme.SURFACE_ALT);
        f.setForeground(UiTheme.INK);
        f.setCaretColor(UiTheme.ACCENT);
        f.setBorder(UiTheme.fieldBorder());
        f.setPreferredSize(new Dimension(10, 38));
    }

    private static void styleCombo(JComboBox<?> combo) {
        UiTheme.styleCombo(combo);
    }

    private static JButton primaryButton(String text) {
        return UiTheme.primaryButton(text);
    }

    private static JButton secondaryButton(String text) {
        return UiTheme.secondaryButton(text);
    }
}
