package blockchain;

import java.util.List;
import templarcoin.Transaction;
import ticketservice.TicketException;
import ticketservice.TicketRecord;
import ticketservice.TicketState;
import utils.Conversion;

/**
 * Valida blocos e cadeias inteiras. É o que um nó usa para decidir se aceita
 * um bloco ou uma cadeia recebidos de outro nó da rede, e para verificar o
 * ficheiro blockchain.bc ao abrir.
 *
 * Um bloco é válido se:
 * 1. estiver ligado ao bloco anterior (previousHash = hash do último bloco);
 * 2. o hash estiver correto e cumprir o proof-of-work (começa com zeros);
 * 3. a dificuldade não for menor que a da rede;
 * 4. o conteúdo for válido: um registo de bilhetes tem de cumprir as regras
 *    do TicketState; uma transferência de moedas (Transaction) é aceite.
 *
 * Regras novas (por exemplo, validar moedas ou o CheckIn) entram no ponto 4,
 * sem mudar a forma como a rede usa esta classe.
 */
public class ChainValidator {

    /**
     * previousHash do primeiro bloco da cadeia (génese).
     */
    public static final String GENESIS_PREVIOUS_HASH = "000000";

    /**
     * Verifica se o bloco pode ser acrescentado no fim da cadeia dada.
     *
     * @param block o bloco novo
     * @param chain a cadeia atual, sem o bloco novo (vazia para o génese)
     * @throws InvalidBlockException com o motivo, se o bloco não for válido
     */
    public static void checkBlock(Block block, List<Block> chain) throws InvalidBlockException {
        // 1. ligação ao bloco anterior
        String expectedPrevious = chain.isEmpty() ? GENESIS_PREVIOUS_HASH : chain.getLast().getCurrentHash();
        if (!expectedPrevious.equals(block.getPreviousHash())) {
            throw new InvalidBlockException("O bloco não está ligado ao último bloco da cadeia");
        }
        // 2. hash correto e proof-of-work
        if (!block.isValid()) {
            throw new InvalidBlockException("Hash errado ou proof-of-work inválido");
        }
        // 3. ninguém pode minerar com uma dificuldade menor que a da rede
        if (block.getDificulty() < BlockChain.DIFICULTY) {
            throw new InvalidBlockException("Dificuldade " + block.getDificulty()
                    + " menor que a da rede (" + BlockChain.DIFICULTY + ")");
        }
        // 4. conteúdo do bloco
        checkData(block, chain);
    }

    private static void checkData(Block block, List<Block> chain) throws InvalidBlockException {
        Object data;
        try {
            data = Conversion.stringToObject(block.getData());
        } catch (Exception e) {
            throw new InvalidBlockException("Conteúdo do bloco ilegível");
        }
        if (data instanceof TicketRecord record) {
            try {
                TicketState.of(chain).check(record);
            } catch (TicketException e) {
                throw new InvalidBlockException(e.getMessage());
            }
        } else if (data instanceof Transaction) {
            // TODO (item 10): validar assinatura e saldo da transferência de moedas
        } else {
            throw new InvalidBlockException("Tipo de conteúdo desconhecido");
        }
    }

    public static boolean isValidBlock(Block block, List<Block> chain) {
        try {
            checkBlock(block, chain);
            return true;
        } catch (InvalidBlockException e) {
            return false;
        }
    }

    /**
     * Verifica a cadeia inteira, bloco a bloco, desde o génese.
     *
     * @throws InvalidBlockException com o número do primeiro bloco inválido e o motivo
     */
    public static void checkChain(List<Block> chain) throws InvalidBlockException {
        if (chain == null || chain.isEmpty()) {
            throw new InvalidBlockException("Cadeia vazia");
        }
        for (int i = 0; i < chain.size(); i++) {
            try {
                checkBlock(chain.get(i), chain.subList(0, i));
            } catch (InvalidBlockException e) {
                throw new InvalidBlockException("Bloco " + i + ": " + e.getMessage());
            }
        }
    }

    public static boolean isValidChain(List<Block> chain) {
        try {
            checkChain(chain);
            return true;
        } catch (InvalidBlockException e) {
            return false;
        }
    }
}
