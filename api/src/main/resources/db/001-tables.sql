--liquibase formatted sql

--changeset robin:cohort
create table cohort (
    id          smallint primary key,
    slug        text        not null unique check (slug ~ '^[a-z-]{1,40}$'),
    name        text        not null,
    story       text        not null,
    threshold   real        not null check (threshold > 0 and threshold < 1),
    starts_at   timestamptz not null,
    changed_at  timestamptz,
    baseline_id smallint references cohort (id)
);
comment on table cohort is 'A group of patients scored by one model. A monitored year points to the validation set it is compared with, and that one points nowhere.';
--rollback drop table cohort;

--changeset robin:stay
create table stay (
    id          integer primary key,
    cohort_id   smallint    not null references cohort (id),
    source_site char(1)     not null check (source_site in ('A', 'B')),
    source_id   integer     not null,
    admitted_at timestamptz not null
);
-- Every chart reads one cohort in order of admission.
create index stay_by_admission on stay (cohort_id, admitted_at) include (id);
--rollback drop table stay;

--changeset robin:prediction
create table prediction (
    stay_id integer  not null references stay (id),
    hour    smallint not null check (hour > 0),
    score   real     not null check (score >= 0 and score <= 1),
    primary key (stay_id, hour) include (score)
);
comment on table prediction is 'One score for every hour in the ICU. The score was there at stay.admitted_at + hour.';
--rollback drop table prediction;

--changeset robin:outcome
create table outcome (
    stay_id    integer primary key references stay (id),
    onset_hour smallint check (onset_hour > 0),
    known_at   timestamptz not null
);
comment on table outcome is 'Sepsis is known at its onset, no sepsis only when the patient leaves. known_at is what lets a chart be drawn as it looked on an earlier day.';
--rollback drop table outcome;
