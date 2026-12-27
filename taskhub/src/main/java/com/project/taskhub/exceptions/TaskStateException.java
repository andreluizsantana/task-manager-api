package com.project.taskhub.exceptions;

public class TaskStateException extends RuntimeException {
    public TaskStateException() {
        super("Apenas o processamento de vencimentos pode marcar uma tarefa como não executada.");
    }
}
