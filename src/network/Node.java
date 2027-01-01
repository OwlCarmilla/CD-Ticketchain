package network;

import blockchain.Block;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.ArrayList;

/**
 * Interface remota (RMI) de um nó da rede Ticketchain.
 *
 * Cada PC corre um nó com a sua própria cópia da blockchain. Os nós ligam-se
 * uns aos outros pelo endereço "ip:porta" e trocam blocos através destes
 * métodos.
 *
 * Fluxo previsto:
 * - entrar na rede: o nó novo chama connect() no peer e depois
 *   blockchain.replaceChain(peer.getChain()) para ficar com a cadeia da rede;
 * - minar: depois de minar um bloco, o nó chama receiveBlock() em todos os peers;
 * - receber: receiveBlock() usa blockchain.addBlock(); se o bloco não encaixar
 *   (fork), pede getChain() a quem o enviou e usa blockchain.replaceChain().
 */
public interface Node extends Remote {

    /**
     * Nome com que o nó é registado no registo RMI.
     */
    String SERVICE_NAME = "TicketchainNode";

    /**
     * Porta por omissão do registo RMI (tem de estar aberta na firewall).
     */
    int DEFAULT_PORT = 1099;

    /**
     * Endereço deste nó, no formato "ip:porta".
     */
    String getAddress() throws RemoteException;

    /**
     * A cópia completa da blockchain deste nó.
     */
    ArrayList<Block> getChain() throws RemoteException;

    /**
     * Recebe um bloco minerado noutro nó.
     *
     * @param block o bloco novo
     * @param fromAddress endereço "ip:porta" do nó que o enviou (para lhe pedir
     * a cadeia inteira, se o bloco não encaixar)
     */
    void receiveBlock(Block block, String fromAddress) throws RemoteException;

    /**
     * Outro nó liga-se a este. Este nó guarda-o na lista de peers, para lhe
     * enviar os blocos que minar a partir de agora.
     *
     * @param address endereço "ip:porta" do nó que se está a ligar
     */
    void connect(String address) throws RemoteException;
}
