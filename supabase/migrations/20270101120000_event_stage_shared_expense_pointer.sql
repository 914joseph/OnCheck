-- A despesa compartilhada ainda não sobe ao remoto: o app grava shared_expenses só no Room.
-- A FK fazia o upsert da etapa falhar e, com isso, a edição, o vínculo e a foto do evento
-- da família ficavam só no aparelho. O ponteiro continua um uuid, como event_links.expense_id.

alter table public.event_stages
  drop constraint if exists event_stages_shared_expense_id_fkey;
