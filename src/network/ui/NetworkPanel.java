package network.ui;

import blockchain.Block;
import blockchain.BlockChain;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import network.Node;
import network.NodeImpl;

/**
 * Separador "Rede" da janela de login: iniciar o nó deste PC, ligar a outro
 * nó e ver os peers e os blocos enviados e recebidos.
 */
public class NetworkPanel extends JPanel {

    private final JComboBox<String> cmbIp = new JComboBox<>();
    private final JTextField txtPort = new JTextField(String.valueOf(Node.DEFAULT_PORT), 6);
    private final JButton btStart = new JButton("Iniciar nó");
    private final JTextField txtPeer = new JTextField(16);
    private final JButton btConnect = new JButton("Ligar");
    private final JLabel lblStatus = new JLabel("Nó parado: a blockchain só existe neste PC");
    private final JLabel lblChain = new JLabel();
    private final DefaultListModel<String> peersModel = new DefaultListModel<>();
    private final JTextArea txtLog = new JTextArea();

    public NetworkPanel() {
        setLayout(new BorderLayout(5, 5));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // IPs deste PC (o primeiro costuma ser o da rede Wi-Fi / cabo)
        for (String ip : localAddresses()) {
            cmbIp.addItem(ip);
        }
        cmbIp.setEditable(true);

        JPanel me = new JPanel(new FlowLayout(FlowLayout.LEFT));
        me.setBorder(BorderFactory.createTitledBorder("Este nó"));
        me.add(new JLabel("IP"));
        me.add(cmbIp);
        me.add(new JLabel("Porta"));
        me.add(txtPort);
        me.add(btStart);

        JPanel peer = new JPanel(new FlowLayout(FlowLayout.LEFT));
        peer.setBorder(BorderFactory.createTitledBorder("Ligar a outro nó (ip:porta)"));
        peer.add(txtPeer);
        peer.add(btConnect);
        btConnect.setEnabled(false);

        JPanel status = new JPanel(new GridLayout(0, 1));
        status.add(lblStatus);
        status.add(lblChain);

        JPanel top = new JPanel(new BorderLayout());
        JPanel forms = new JPanel(new GridLayout(0, 1));
        forms.add(me);
        forms.add(peer);
        top.add(forms, BorderLayout.CENTER);
        top.add(status, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JScrollPane peersScroll = new JScrollPane(new JList<>(peersModel));
        peersScroll.setBorder(BorderFactory.createTitledBorder("Peers"));
        txtLog.setEditable(false);
        JScrollPane logScroll = new JScrollPane(txtLog);
        logScroll.setBorder(BorderFactory.createTitledBorder("Registo da rede"));
        JPanel center = new JPanel(new BorderLayout(5, 5));
        center.add(peersScroll, BorderLayout.WEST);
        center.add(logScroll, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        btStart.addActionListener(e -> startNode());
        btConnect.addActionListener(e -> connect());
        // mostra o tamanho da cadeia sempre que muda (bloco minerado, recebido, cadeia trocada)
        BlockChain.addChangeListener(this::showChain);
        showChain();
    }

    private void startNode() {
        String ip = String.valueOf(cmbIp.getSelectedItem()).trim();
        int port;
        try {
            port = Integer.parseInt(txtPort.getText().trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Porta inválida", "Rede", JOptionPane.WARNING_MESSAGE);
            return;
        }
        btStart.setEnabled(false);
        runInBackground(() -> {
            try {
                NodeImpl node = NodeImpl.start(ip, port);
                node.addLogListener(this::addLog);
                SwingUtilities.invokeLater(() -> {
                    lblStatus.setText("Nó ativo em " + node.getAddress()
                            + " (dê este endereço ao outro PC)");
                    cmbIp.setEnabled(false);
                    txtPort.setEnabled(false);
                    btConnect.setEnabled(true);
                    addLog("Nó iniciado em " + node.getAddress());
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    btStart.setEnabled(true);
                    JOptionPane.showMessageDialog(this, "Não foi possível iniciar o nó: " + ex.getMessage(),
                            "Rede", JOptionPane.ERROR_MESSAGE);
                });
            }
        });
    }

    private void connect() {
        NodeImpl node = NodeImpl.getInstance();
        String peer = txtPeer.getText().trim();
        if (node == null || peer.isEmpty()) {
            return;
        }
        btConnect.setEnabled(false);
        runInBackground(() -> {
            String error = null;
            try {
                node.connectTo(peer);
            } catch (Exception ex) {
                error = ex.getMessage();
            }
            String result = error;
            SwingUtilities.invokeLater(() -> {
                btConnect.setEnabled(true);
                if (result != null) {
                    JOptionPane.showMessageDialog(this, "Não foi possível ligar a " + peer + ":\n" + result
                            + "\n\nConfirme o IP e a porta, que o outro nó está iniciado e que a firewall deixa passar.",
                            "Rede", JOptionPane.ERROR_MESSAGE);
                }
            });
        });
    }

    private void addLog(String line) {
        SwingUtilities.invokeLater(() -> {
            txtLog.append(line + "\n");
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
            refreshPeers();
        });
    }

    private void refreshPeers() {
        NodeImpl node = NodeImpl.getInstance();
        peersModel.clear();
        if (node != null) {
            for (String p : node.getPeers()) {
                peersModel.addElement(p);
            }
        }
    }

    private void showChain() {
        runInBackground(() -> {
            try {
                List<Block> chain = new BlockChain().snapshot();
                String text = "Blockchain: " + chain.size() + " blocos · último "
                        + chain.getLast().getCurrentHash().substring(0, 12) + "...";
                SwingUtilities.invokeLater(() -> lblChain.setText(text));
            } catch (Exception e) {
            }
        });
    }

    /**
     * Endereços IPv4 deste PC. Primeiro o da ligação principal (Wi-Fi ou cabo),
     * depois os outros (por exemplo, adaptadores virtuais), e no fim o
     * 127.0.0.1, que só serve para testar dois nós no mesmo PC.
     */
    private static List<String> localAddresses() {
        List<String> list = new ArrayList<>();
        String main = mainAddress();
        if (main != null) {
            list.add(main);
        }
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    // 169.254.x.x: endereço automático de um adaptador sem rede
                    if (addr instanceof Inet4Address && !addr.isLinkLocalAddress()
                            && !list.contains(addr.getHostAddress())) {
                        list.add(addr.getHostAddress());
                    }
                }
            }
        } catch (Exception e) {
        }
        list.add("127.0.0.1");
        return list;
    }

    /**
     * IP da ligação que o sistema usa para sair para a rede. "Ligar" um socket
     * UDP não envia nada: só pergunta ao sistema que interface usaria.
     */
    private static String mainAddress() {
        try (DatagramSocket s = new DatagramSocket()) {
            s.connect(InetAddress.getByName("8.8.8.8"), 53);
            String ip = s.getLocalAddress().getHostAddress();
            return ip.equals("0.0.0.0") ? null : ip;
        } catch (Exception e) {
            return null;
        }
    }

    private static void runInBackground(Runnable task) {
        Thread t = new Thread(task);
        t.setDaemon(true);
        t.start();
    }

    private static final long serialVersionUID = 1L;
}
