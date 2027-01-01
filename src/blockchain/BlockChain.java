//::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::: 
//::                                                                         ::
//::     Antonio Manuel Rodrigues Manso                                      ::
//::                                                                         ::
//::     I N S T I T U T O    P O L I T E C N I C O   D E   T O M A R        ::
//::     Escola Superior de Tecnologia de Tomar                              ::
//::     e-mail: manso@ipt.pt                                                ::
//::     url   : http://orion.ipt.pt/~manso                                  ::
//::                                                                         ::
//::     This software was build with the purpose of investigate and         ::
//::     learning.                                                           ::
//::                                                                         ::
//::                                                               (c)2026   ::
//:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
 //////////////////////////////////////////////////////////////////////////////

package blockchain;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.List;
import templarcoin.Transaction;
import utils.SecurityUtils;

/**
 * Created on 07/10/2026, 17:45:54
 *
 * @author manso - computer
 */
public class BlockChain {
    
    public static  int DIFICULTY = 3;

    public static final String FILENAME = "blockchain.bc";

    ArrayList<Block> chain = new ArrayList<>();

    public BlockChain() throws IOException {
        //read blockchain from file
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(FILENAME))) {
            chain = (ArrayList<Block>) in.readObject();
        } catch (Exception e) {
            reset();
        }
    }

    public void reset() {
        try {
            //creates new blockchain
            String prev = "000000";
            // primeira execução: as chaves não estão no git, por isso cria as do MASTER
            if (!java.nio.file.Files.exists(java.nio.file.Paths.get("MASTER.pub"))) {
                java.security.KeyPair kp = SecurityUtils.generateKeyPair(2048);
                SecurityUtils.savePublicKey(kp.getPublic(), "MASTER");
                SecurityUtils.savePrivateKey(kp.getPrivate(), "MASTER", "123qwe");
            }
            PrivateKey priv = SecurityUtils.loadPrivateKey("MASTER", "123qwe");
            Transaction genesis = new Transaction("MASTER", "System", 1000, priv);
            System.out.println("Genesis " + genesis.toString());
            String data = genesis.toBase64();     
            int nonce = MinerPOW.getNonceP(prev + data + DIFICULTY, DIFICULTY);
            String current = utils.SecurityUtils.getHash(prev + data + DIFICULTY + nonce);                        
            Block b = new Block(prev, data, nonce, DIFICULTY, current);
            chain.add(b);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not create genesis block", ex);
        }
    }

    /**
     * Volta a ler a cadeia do ficheiro, para não perder blocos minerados
     * noutras janelas abertas. Se o ficheiro ainda não existir, mantém a atual.
     */
    public synchronized void reload() {
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(FILENAME))) {
            chain = (ArrayList<Block>) in.readObject();
        } catch (Exception e) {
        }
    }

    public synchronized void addData(String data) {
        // junta-se à versão mais recente da cadeia antes de minerar
        reload();
        String prev = chain.getLast().getCurrentHash();
        int nonce = MinerPOW.getNonceP(prev + data + DIFICULTY, DIFICULTY);
        String current = utils.SecurityUtils.getHash(prev + data + DIFICULTY + nonce);
        Block b = new Block(prev, data, nonce, DIFICULTY, current);
        chain.add(b);
        save();
    }

    private void save() {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(FILENAME))) {
            out.writeObject(chain);
        } catch (Exception e) {
        }
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    //:::::::::::::     REDE     :::::::::::::::::::

    /**
     * Acrescenta um bloco minerado noutro nó, se for válido e encaixar no fim
     * da cadeia.
     *
     * @throws InvalidBlockException se o bloco não for válido ou não encaixar
     * (nesse caso o nó deve pedir a cadeia inteira ao outro nó: pode haver um fork)
     */
    public synchronized void addBlock(Block block) throws InvalidBlockException {
        reload();
        ChainValidator.checkBlock(block, chain);
        chain.add(block);
        save();
    }

    /**
     * Troca a cadeia local pela de outro nó, se essa for válida e "melhor":
     * - ganha a cadeia mais longa;
     * - com o mesmo tamanho, ganha a que tem o último hash menor (assim os dois
     *   nós escolhem sempre a mesma, por exemplo dois génese diferentes).
     *
     * Serve para um nó novo entrar na rede (fica com a cadeia do outro em vez
     * do seu génese) e para resolver forks.
     *
     * @return true se a cadeia local foi substituída
     */
    public synchronized boolean replaceChain(List<Block> other) {
        reload();
        if (!ChainValidator.isValidChain(other) || !isBetter(other, chain)) {
            return false;
        }
        chain = new ArrayList<>(other);
        save();
        return true;
    }

    private static boolean isBetter(List<Block> other, List<Block> current) {
        if (other.size() != current.size()) {
            return other.size() > current.size();
        }
        return other.getLast().getCurrentHash().compareTo(current.getLast().getCurrentHash()) < 0;
    }

    public Block getLastBlock() {
        return chain.getLast();
    }

    public String toString() {
        StringBuilder txt = new StringBuilder();
        for (Block block : chain) {
            txt.append("\n").append(block.toString());
        }
        return txt.toString();
    }

    public ArrayList<Block> getChain() {
        return chain;
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    private static final long serialVersionUID = 202610071745L;
    //:::::::::::::::::::::::::::  Copyright(c) M@nso  2026  :::::::::::::::::::


///////////////////////////////////////////////////////////////////////////
}
