ALTER TABLE tasks ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Preserve unassigned legacy rows without allowing new ones.
ALTER TABLE tasks ADD CONSTRAINT task_owner_required CHECK (user_id IS NOT NULL) NOT VALID;
ALTER TABLE tasks ADD CONSTRAINT task_status_valid CHECK
    (status IN ('PENDENTE','EM_ANDAMENTO','CONCLUIDO','CANCELADO','NAO_EXECUTADA')) NOT VALID;
ALTER TABLE tasks ADD CONSTRAINT task_recurrence_valid CHECK (
    tipo_recorrencia IS NOT NULL AND (
        (tipo_recorrencia = 'UNICA' AND task_group_id IS NULL AND ocorrencia IS NULL)
        OR (tipo_recorrencia = 'MENSAL' AND task_group_id IS NOT NULL
            AND ocorrencia IS NOT NULL AND ocorrencia BETWEEN 1 AND 36 AND data_execucao IS NOT NULL)
    )
) NOT VALID;
ALTER TABLE task_group ADD CONSTRAINT group_monthly CHECK
    (frequency = 'MENSAL' AND total_recorrencia IS NOT NULL AND total_recorrencia BETWEEN 1 AND 36) NOT VALID;
CREATE UNIQUE INDEX ux_group_occurrence ON tasks(task_group_id, ocorrencia) WHERE task_group_id IS NOT NULL;
CREATE INDEX ix_tasks_due ON tasks(status, data_execucao) WHERE data_execucao IS NOT NULL;
CREATE INDEX ix_tasks_owner_page ON tasks(user_id, id);
