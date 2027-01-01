package network;

import blockchain.Block;
import blockchain.BlockChain;
import blockchain.InvalidBlockException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Consumer;

/**
 * Nó da rede Ticketchain (servidor RMI). Há um por programa.
 *
 * - Outros nós chamam os métodos da interface Node (getChain, receiveBlock,
 *   connect) através da rede.
 * - Este nó chama os mesmos métodos nos seus peers para lhes enviar os blocos
 *   que mina e para descarregar a cadeia deles.
 */
public class NodeImpl extends UnicastRemoteObject implements Node {

    private static NodeImpl instance; // o nó deste programa (null enquanto não for iniciado)

    private final String address;                                       // "ip:porta" deste nó
    private final BlockChain blockchain;
    private final Set<String> peers = new CopyOnWriteArraySet<>();      // endereços dos outros nós
    private final List<Consumer<String>> logListeners = new CopyOnWriteArrayList<>();

    private NodeImpl(String host, int port) throws Exception {
        // o objeto remoto usa a mesma porta que o registo: só é preciso abrir uma porta na firewall
        super(port);
        this.address = host + ":" + port;
        this.blockchain = new BlockChain();
    }

    /**
     * Inicia o nó deste programa: cria o registo RMI na porta dada e publica
     * o nó com o nome Node.SERVICE_NAME.
     *
     * @param host o IP deste PC na rede (é o endereço que os outros nós vão usar)
     * @param port a porta do registo RMI (por omissão 1099)
     */
    public static synchronized NodeImpl start(String host, int port) throws Exception {
        if (instance != null) {
            throw new IllegalStateException("O nó já está iniciado em " + instance.address);
        }
        // sem isto, o RMI pode anunciar 127.0.0.1 e o outro PC não consegue responder
        System.setProperty("java.rmi.server.hostname", host);
        // não ficar muito tempo à espera de um PC que não responde
        System.setProperty("sun.rmi.transport.tcp.responseTimeout", "5000");
        System.setProperty("sun.rmi.transport.proxy.connectTimeout", "5000");

        Registry registry = LocateRegistry.createRegistry(port);
        NodeImpl node = new NodeImpl(host, port);
        registry.rebind(SERVICE_NAME, node);

        // cada bloco minerado neste PC é enviado a todos os peers
        BlockChain.addMinedListener(node::broadcast);
        instance = node;
        node.log("Nó iniciado em " + node.address);
        return node;
    }

    /**
     * O nó deste programa, ou null se ainda não foi iniciado.
     */
    public static NodeImpl getInstance() {
        return instance;
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    //:::::::::::::     MÉTODOS REMOTOS (chamados pelos outros nós)     :::::::::::::::::::

    @Override
    public String getAddress() {
        return address;
    }

    @Override
    public ArrayList<Block> getChain() {
        return blockchain.snapshot();
    }

    @Override
    public void receiveBlock(Block block, String fromAddress) {
        if (blockchain.contains(block.getCurrentHash())) {
            return; // já o temos
        }
        peers.add(fromAddress);
        try {
            blockchain.addBlock(block);
            log("Bloco recebido de " + fromAddress + ": " + shortHash(block));
            // passa aos restantes peers (necessário com 3 ou mais nós)
            relay(block, fromAddress);
        } catch (InvalidBlockException e) {
            // o bloco não encaixa: um dos dois está atrasado ou houve um fork
            log("Bloco de " + fromAddress + " não encaixa (" + e.getMessage() + "), a comparar cadeias");
            runInBackground(() -> syncWith(fromAddress));
        }
    }

    @Override
    public void connect(String peerAddress) {
        if (peers.add(peerAddress)) {
            log("Novo peer: " + peerAddress);
        }
        // descarrega a cadeia de quem se ligou (numa thread à parte, para não
        // bloquear a chamada remota que está a decorrer)
        runInBackground(() -> syncWith(peerAddress));
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    //:::::::::::::     AÇÕES DESTE NÓ     :::::::::::::::::::

    /**
     * Liga-se a outro nó: este nó passa a ser peer dele e vice-versa, e fica
     * com a melhor das duas cadeias (assim um nó novo "entra na rede").
     *
     * @param peerAddress "ip:porta" do outro nó
     */
    public void connectTo(String peerAddress) throws Exception {
        peerAddress = normalize(peerAddress);
        if (peerAddress.equals(address)) {
            throw new IllegalArgumentException("Esse é o endereço deste nó");
        }
        Node peer = lookup(peerAddress);
        peer.connect(address);
        peers.add(peerAddress);
        log("Ligado a " + peerAddress);
        syncWith(peer, peerAddress);
    }

    /**
     * Envia um bloco minerado neste PC a todos os peers.
     */
    public void broadcast(Block block) {
        relay(block, null);
    }

    private void relay(Block block, String exceptAddress) {
        for (String peer : peers) {
            if (!peer.equals(exceptAddress)) {
                runInBackground(() -> {
                    try {
                        lookup(peer).receiveBlock(block, address);
                        log("Bloco enviado para " + peer + ": " + shortHash(block));
                    } catch (Exception e) {
                        log("Falha ao enviar para " + peer + ": " + e.getMessage());
                    }
                });
            }
        }
    }

    /**
     * Compara a cadeia local com a do peer e fica com a melhor. Se a local for
     * a melhor, envia ao peer o último bloco, para ele fazer o mesmo.
     */
    private void syncWith(String peerAddress) {
        try {
            syncWith(lookup(peerAddress), peerAddress);
        } catch (Exception e) {
            log("Não foi possível sincronizar com " + peerAddress + ": " + e.getMessage());
        }
    }

    private void syncWith(Node peer, String peerAddress) throws RemoteException {
        ArrayList<Block> theirs = peer.getChain();
        if (blockchain.replaceChain(theirs)) {
            log("Cadeia atualizada a partir de " + peerAddress + " (" + theirs.size() + " blocos)");
        } else {
            ArrayList<Block> ours = blockchain.snapshot();
            if (!ours.getLast().getCurrentHash().equals(theirs.getLast().getCurrentHash())) {
                // a nossa é melhor: o peer vai pedi-la ao ver que o bloco não encaixa
                peer.receiveBlock(ours.getLast(), address);
            }
        }
    }

    public List<String> getPeers() {
        return new ArrayList<>(peers);
    }

    public void addLogListener(Consumer<String> listener) {
        logListeners.add(listener);
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    //:::::::::::::     AUXILIARES     :::::::::::::::::::

    private static Node lookup(String peerAddress) throws Exception {
        String[] parts = normalize(peerAddress).split(":");
        Registry registry = LocateRegistry.getRegistry(parts[0], Integer.parseInt(parts[1]));
        return (Node) registry.lookup(SERVICE_NAME);
    }

    // "192.168.1.10" -> "192.168.1.10:1099"
    private static String normalize(String peerAddress) {
        peerAddress = peerAddress.trim();
        return peerAddress.contains(":") ? peerAddress : peerAddress + ":" + DEFAULT_PORT;
    }

    private static String shortHash(Block b) {
        return b.getCurrentHash().substring(0, 10) + "...";
    }

    private void log(String message) {
        String line = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + message;
        System.out.println("[rede] " + line);
        for (Consumer<String> l : logListeners) {
            l.accept(line);
        }
    }

    private static void runInBackground(Runnable task) {
        Thread t = new Thread(task);
        t.setDaemon(true);
        t.start();
    }

    private static final long serialVersionUID = 1L;
}
