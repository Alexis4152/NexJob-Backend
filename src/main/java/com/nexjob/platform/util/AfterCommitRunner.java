package com.nexjob.platform.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Ejecuta efectos secundarios (envio de correos, notificaciones in-app) estrictamente despues
 * de que la transaccion de base de datos haya hecho COMMIT exitoso. Si no existe una
 * sincronizacion transaccional activa (ej. en pruebas unitarias con mocks), ejecuta la accion
 * de forma inmediata.
 */
public final class AfterCommitRunner {

    private static final Logger log = LoggerFactory.getLogger(AfterCommitRunner.class);

    private AfterCommitRunner() {
    }

    public static void run(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception ex) {
                        log.error("Error ejecutando accion post-commit", ex);
                    }
                }
            });
        } else {
            action.run();
        }
    }
}
