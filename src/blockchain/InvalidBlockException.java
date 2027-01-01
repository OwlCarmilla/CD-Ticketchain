package blockchain;

/**
 * Lançada quando um bloco (ou uma cadeia) não é válido.
 * A mensagem explica o motivo.
 */
public class InvalidBlockException extends Exception {

    public InvalidBlockException(String message) {
        super(message);
    }

    private static final long serialVersionUID = 1L;
}
