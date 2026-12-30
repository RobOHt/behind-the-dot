--liquibase formatted sql

--changeset robin:years
insert into cohort (id, slug, name, story, threshold, starts_at, changed_at, baseline_id) values
    (1, 'validation', 'Validation set', 'The 4,000 stays the model was checked on before it went live.', 0.06, '2025-01-06Z', null, null),
    (2, 'steady', 'Nothing changes', 'The same hospital and the same model, all year. Every alarm on this page is a false one.', 0.06, '2026-01-05Z', null, 1),
    (3, 'second-hospital', 'New hospital', 'From July 6 the patients come from a second hospital that the model was not trained on.', 0.06, '2026-01-05Z', '2026-07-06Z', 1),
    (4, 'labs-missing', 'Labs stop arriving', 'From July 6 no lab results reach the model. It keeps scoring from vital signs, age and time in the ICU.', 0.06, '2026-01-05Z', '2026-07-06Z', 1),
    (5, 'fahrenheit', 'Wrong temperature unit', 'From July 6 temperatures reach the model in Fahrenheit. It was trained on Celsius.', 0.06, '2026-01-05Z', '2026-07-06Z', 1);
--rollback delete from cohort;
