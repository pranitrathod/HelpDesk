-- Execute once in one transaction on the legacy Neon database.
-- Public demo credentials are unchanged; these hashes are only for the known demo passwords.
DO $migration$
BEGIN
  IF to_regclass('public.workspace_members') IS NULL THEN
    RAISE EXCEPTION 'Legacy workspace tables are missing; migration already applied or wrong database';
  END IF;
  LOCK TABLE app_users, workspace_members, customer_accounts, registered_users, tickets,
    ticket_journal, ticket_charges, ticket_comments, ticket_requests, incident_reviews,
    customer_feedback, audit_logs IN ACCESS EXCLUSIVE MODE;
  CREATE TEMP TABLE demo_identity(login text primary key, password_hash text not null) ON COMMIT DROP;
  INSERT INTO demo_identity VALUES
    ('Asha Rao','{bcrypt}$2a$10$Mnilu6B9bOZFftYwOEiQg.kHY/ZRLmF7VxqTVI/bn85bM3RTsNlKi'),
    ('Kabir Shah','{bcrypt}$2a$10$QK700nXJXlAuf2XWwgFmwe90MNNso2p8OQQUj1740LAOD36.8A/ru'),
    ('Neha Iyer','{bcrypt}$2a$10$wrj/5CB8mVvE5Mk2y3yYle5EHDdDKqK7Zghyxcquk0MbLewheWFhy'),
    ('Priya Nair','{bcrypt}$2a$10$GASr8siGfAivo41XbBkXbea1pMVSqPsW1phBS93RrxRZG8jg.GdHS'),
    ('Arjun Das','{bcrypt}$2a$10$9pA9AB9V5uj1VtQYOihoou5TLKyAOL45ABOLhB4c6not9lA0mdefS'),
    ('Sara Roy','{bcrypt}$2a$10$fqYtLQGDpQ6O9mlySZ2SmO7cgKeFcd/0hO5jF//XaeUOVez.PeaBW'),
    ('Riya Sen','{bcrypt}$2a$10$WkokoMJXvXH8hDleCRJS7e0nj7KfRGynng8eFawYtioLYo02UvS6G'),
    ('Dev Patel','{bcrypt}$2a$10$eUWh3/zeEBC06j/ZAFT53uBrCIdq3rBCVuIZigx9pWNpaCRiUCzCu'),
    ('Meera Joshi','{bcrypt}$2a$10$A8LQ2DUJbooY99ohMvCoFupR78IbD6uYTV1.6D1GlvlWErB2hV.qG'),
    ('Anil Singh','{bcrypt}$2a$10$s9cnGx3/fq4SMXRSojnDl.XZTYcRdAb10Yf/G6U4UkdgulMfjOrTm'),
    ('Zoya Khan','{bcrypt}$2a$10$ImHJ.Y7vW/54bTOvmp4sJ.NrQHikwOjMpe1mK61hfI47Yw5y3weNe');
  CREATE TEMP TABLE user_merge ON COMMIT DROP AS
    SELECT m.user_id AS old_id, min(m.user_id) OVER(PARTITION BY m.login) AS keep_id, m.login
    FROM workspace_members m JOIN demo_identity d ON d.login=m.login;
  IF (SELECT count(distinct login) FROM user_merge) <> 11 THEN
    RAISE EXCEPTION 'Expected all eleven sample profiles';
  END IF;

  ALTER TABLE app_users ADD COLUMN username varchar(64);
  ALTER TABLE app_users ADD COLUMN demo boolean NOT NULL DEFAULT false;
  ALTER TABLE app_users ALTER COLUMN email DROP NOT NULL;
  ALTER TABLE app_users ALTER COLUMN email TYPE varchar(254);
  ALTER TABLE tickets ADD COLUMN duplicate_of_id bigint;

  -- Keep the actual user-provided address on the canonical row.
  UPDATE app_users u SET username=lower(m.login), demo=true,
      name=m.login, password_hash=d.password_hash,
      email=CASE WHEN u.email LIKE '%@example.invalid' THEN lower(replace(m.login,' ','.'))||'@example.com'
                ELSE lower(u.email) END
  FROM user_merge m JOIN demo_identity d ON d.login=m.login
  WHERE m.old_id=m.keep_id AND u.id=m.keep_id;

  UPDATE app_users u SET username=c.login, name=c.display_name,
      password_hash=c.password_hash,
      email=CASE WHEN u.email LIKE '%@example.invalid' THEN NULL ELSE lower(u.email) END
  FROM customer_accounts c JOIN registered_users r ON r.login=c.login
  WHERE u.id=r.user_id;
  INSERT INTO app_users(active,created_at,name,username,email,password_hash,role,demo)
    SELECT true,current_timestamp,c.display_name,c.login,NULL,c.password_hash,'USER',false
    FROM customer_accounts c WHERE NOT EXISTS(SELECT 1 FROM registered_users r WHERE r.login=c.login);
  IF EXISTS(SELECT 1 FROM app_users u WHERE username IS NULL
      AND NOT EXISTS(SELECT 1 FROM user_merge m WHERE m.old_id=u.id AND m.old_id<>m.keep_id)) THEN
    RAISE EXCEPTION 'Unmapped user; refusing to delete or guess identity';
  END IF;

  -- Preserve every ticket, receipt, comment and history row and repoint identity references.
  UPDATE tickets t SET requester_id=m.keep_id FROM user_merge m WHERE t.requester_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE tickets t SET assignee_id=m.keep_id FROM user_merge m WHERE t.assignee_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE ticket_comments t SET author_id=m.keep_id FROM user_merge m WHERE t.author_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE ticket_journal t SET actor_id=m.keep_id FROM user_merge m WHERE t.actor_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE ticket_charges t SET customer_id=m.keep_id FROM user_merge m WHERE t.customer_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE customer_feedback t SET customer_id=m.keep_id FROM user_merge m WHERE t.customer_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE audit_logs t SET actor_id=m.keep_id FROM user_merge m WHERE t.actor_id=m.old_id AND m.old_id<>m.keep_id;
  UPDATE ticket_requests t SET requester_id=m.keep_id FROM user_merge m WHERE t.requester_id=m.old_id AND m.old_id<>m.keep_id;

  -- Only archive known untouched copies of the original seeded tickets. Keep #8 (with a comment).
  -- Compare report content, state, assignment, and payment amount/method before marking a duplicate.
  WITH pairs(duplicate_id,keep_id) AS (VALUES
    (2,8),(7,1),(9,3),(10,4),(11,5),(12,6),(13,1),(14,8),(15,3),(16,4),(17,5),(18,6))
  UPDATE tickets t SET duplicate_of_id=k.id
  FROM pairs p JOIN tickets k ON k.id=p.keep_id
  WHERE t.id=p.duplicate_id
    AND (t.requester_id,t.title,t.description,t.priority,t.status)=(k.requester_id,k.title,k.description,k.priority,k.status)
    AND t.assignee_id IS NULL AND k.assignee_id IS NULL
    AND NOT EXISTS(SELECT 1 FROM ticket_comments c WHERE c.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM ticket_requests r WHERE r.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM customer_feedback f WHERE f.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM audit_logs a WHERE a.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM ticket_payments p2 WHERE p2.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM ticket_locations l WHERE l.ticket_id=t.id)
    AND NOT EXISTS(SELECT 1 FROM ticket_charges c WHERE c.ticket_id=t.id AND c.proof IS NOT NULL)
    AND NOT EXISTS(SELECT 1 FROM ticket_journal j WHERE j.ticket_id=t.id AND j.event_type NOT IN ('TICKET_CREATED','PAYMENT_REQUESTED','PAYMENT_COMPLETED','TICKET_RESOLVED'))
    AND NOT EXISTS (
      (SELECT reason,amount,method,paid_at IS NOT NULL FROM ticket_charges WHERE ticket_id=t.id
       EXCEPT SELECT reason,amount,method,paid_at IS NOT NULL FROM ticket_charges WHERE ticket_id=k.id)
      UNION ALL
      (SELECT reason,amount,method,paid_at IS NOT NULL FROM ticket_charges WHERE ticket_id=k.id
       EXCEPT SELECT reason,amount,method,paid_at IS NOT NULL FROM ticket_charges WHERE ticket_id=t.id)
    );

  CREATE TABLE support_scopes(scope varchar(16) primary key check(scope in ('DEMO','PRIVATE')));
  INSERT INTO support_scopes VALUES ('DEMO'),('PRIVATE');
  ALTER TABLE incident_reviews ADD COLUMN scope varchar(16);
  ALTER TABLE incident_reviews ADD COLUMN reviewed_by bigint;
  ALTER TABLE incident_reviews ADD COLUMN reviewed_at timestamp(3);
  UPDATE incident_reviews r SET scope=CASE WHEN EXISTS(SELECT 1 FROM user_merge m WHERE m.old_id=r.owner_id) THEN 'DEMO' ELSE 'PRIVATE' END;
  ALTER TABLE incident_reviews DROP CONSTRAINT incident_reviews_pkey;
  ALTER TABLE incident_reviews DROP COLUMN owner_id;
  ALTER TABLE incident_reviews ALTER COLUMN scope SET NOT NULL;
  ALTER TABLE incident_reviews ADD PRIMARY KEY(scope,revision);

  DROP TABLE registered_users;
  DROP TABLE customer_accounts;
  DROP TABLE workspace_members;
  DELETE FROM app_users u USING user_merge m WHERE u.id=m.old_id AND m.old_id<>m.keep_id;
  ALTER TABLE app_users ALTER COLUMN username SET NOT NULL;
  ALTER TABLE app_users ADD CONSTRAINT uk_user_username UNIQUE(username);
END
$migration$;
