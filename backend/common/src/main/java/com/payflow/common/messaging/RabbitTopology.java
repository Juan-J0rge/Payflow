package com.payflow.common.messaging;

/**
 * Nomes da topologia do RabbitMQ — fonte única de verdade para produtores e consumidores.
 *
 * <pre>
 *                         payflow.events (topic)
 *  account.transaction.completed ──► transaction.ledger-events   (transaction-service)
 *                                └─► notification.ledger-events  (notification-service)
 *  payment.status.changed ────────► transaction.payment-events   (transaction-service)
 *                                └─► notification.payment-events (notification-service)
 *  payment.debit.requested ───────► account.payment-debit-requests (account-service)
 *  payment.debit.processed ───────► payment.debit-results          (payment-service)
 *
 *  Toda fila Q tem uma DLQ "Q.dlq" ligada à exchange payflow.events.dlx (direct).
 * </pre>
 *
 * Uma fila por (consumidor, tipo de evento): cada listener recebe um único tipo de payload,
 * e cada serviço consome no seu ritmo sem afetar os demais.
 */
public final class RabbitTopology {

    public static final String EVENTS_EXCHANGE = "payflow.events";
    public static final String DEAD_LETTER_EXCHANGE = "payflow.events.dlx";

    // Routing keys
    public static final String RK_LEDGER_TRANSACTION_COMPLETED = "account.transaction.completed";
    public static final String RK_PAYMENT_STATUS_CHANGED = "payment.status.changed";
    public static final String RK_PAYMENT_DEBIT_REQUESTED = "payment.debit.requested";
    public static final String RK_PAYMENT_DEBIT_PROCESSED = "payment.debit.processed";

    // Filas
    public static final String Q_TRANSACTION_LEDGER_EVENTS = "transaction.ledger-events";
    public static final String Q_TRANSACTION_PAYMENT_EVENTS = "transaction.payment-events";
    public static final String Q_NOTIFICATION_LEDGER_EVENTS = "notification.ledger-events";
    public static final String Q_NOTIFICATION_PAYMENT_EVENTS = "notification.payment-events";
    public static final String Q_ACCOUNT_PAYMENT_DEBIT_REQUESTS = "account.payment-debit-requests";
    public static final String Q_PAYMENT_DEBIT_RESULTS = "payment.debit-results";

    public static final String DLQ_SUFFIX = ".dlq";

    private RabbitTopology() {
    }
}
