--
-- PostgreSQL database dump
--


-- Dumped from database version 17.12
-- Dumped by pg_dump version 17.12

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: api_environments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_environments (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    name character varying(100) NOT NULL,
    updated_at timestamp(6) without time zone NOT NULL,
    variables_json text,
    user_id uuid
);


--
-- Name: api_monitors; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_monitors (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone,
    interval_seconds integer NOT NULL,
    method character varying(10) NOT NULL,
    name character varying(150) NOT NULL,
    status character varying(20) NOT NULL,
    updated_at timestamp(6) without time zone,
    url character varying(2048) NOT NULL,
    user_id uuid
);


--
-- Name: api_request_collections; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_request_collections (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    description character varying(500),
    name character varying(150) NOT NULL,
    updated_at timestamp(6) without time zone NOT NULL,
    user_id uuid
);


--
-- Name: api_request_executions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_request_executions (
    id uuid NOT NULL,
    error_message character varying(2000),
    executed_at timestamp(6) without time zone NOT NULL,
    execution_status character varying(30),
    request_method character varying(10) NOT NULL,
    request_url character varying(2048) NOT NULL,
    response_body text,
    response_body_truncated boolean NOT NULL,
    response_headers_json text,
    response_time_ms bigint,
    status_code integer,
    saved_request_id uuid NOT NULL,
    environment_id uuid,
    environment_name character varying(100)
);


--
-- Name: api_saved_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.api_saved_requests (
    id uuid NOT NULL,
    request_body text,
    created_at timestamp(6) without time zone NOT NULL,
    headers_json text,
    method character varying(10) NOT NULL,
    name character varying(150) NOT NULL,
    updated_at timestamp(6) without time zone NOT NULL,
    url character varying(2048) NOT NULL,
    collection_id uuid,
    user_id uuid
);


--
-- Name: incidents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.incidents (
    id uuid NOT NULL,
    acknowledged_at timestamp(6) without time zone,
    created_at timestamp(6) without time zone NOT NULL,
    error_message character varying(1000),
    resolved_at timestamp(6) without time zone,
    severity character varying(20) NOT NULL,
    started_at timestamp(6) without time zone NOT NULL,
    status character varying(20) NOT NULL,
    updated_at timestamp(6) without time zone NOT NULL,
    monitor_id uuid NOT NULL
);


--
-- Name: monitoring_results; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.monitoring_results (
    id uuid NOT NULL,
    checked_at timestamp(6) without time zone NOT NULL,
    error_message character varying(1000),
    http_status_code integer,
    response_time_ms bigint,
    status character varying(20) NOT NULL,
    monitor_id uuid NOT NULL
);


--
-- Name: user_accounts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_accounts (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(100) NOT NULL,
    role character varying(20) NOT NULL
);


--
-- Name: user_notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_notifications (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    message character varying(1000) NOT NULL,
    read_at timestamp(6) without time zone,
    title character varying(200) NOT NULL,
    type character varying(50) NOT NULL,
    incident_id uuid,
    user_id uuid NOT NULL
);


--
-- Name: webhook_endpoints; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.webhook_endpoints (
    id uuid NOT NULL,
    active boolean NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    name character varying(150) NOT NULL,
    token_hash character varying(64) NOT NULL,
    user_id uuid
);


--
-- Name: webhook_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.webhook_events (
    id uuid NOT NULL,
    content_type character varying(255),
    headers_json text,
    method character varying(10) NOT NULL,
    payload text,
    received_at timestamp(6) without time zone NOT NULL,
    source_ip character varying(100),
    endpoint_id uuid NOT NULL
);


--
-- Name: webhook_replays; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.webhook_replays (
    id uuid NOT NULL,
    destination_url character varying(2048) NOT NULL,
    error_message character varying(1000),
    replayed_at timestamp(6) without time zone NOT NULL,
    response_status_code integer,
    response_time_ms bigint,
    status character varying(20) NOT NULL,
    event_id uuid NOT NULL
);


--
-- Name: api_environments api_environments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_environments
    ADD CONSTRAINT api_environments_pkey PRIMARY KEY (id);


--
-- Name: api_monitors api_monitors_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_monitors
    ADD CONSTRAINT api_monitors_pkey PRIMARY KEY (id);


--
-- Name: api_request_collections api_request_collections_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_request_collections
    ADD CONSTRAINT api_request_collections_pkey PRIMARY KEY (id);


--
-- Name: api_request_executions api_request_executions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_request_executions
    ADD CONSTRAINT api_request_executions_pkey PRIMARY KEY (id);


--
-- Name: api_saved_requests api_saved_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_saved_requests
    ADD CONSTRAINT api_saved_requests_pkey PRIMARY KEY (id);


--
-- Name: incidents incidents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.incidents
    ADD CONSTRAINT incidents_pkey PRIMARY KEY (id);


--
-- Name: monitoring_results monitoring_results_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.monitoring_results
    ADD CONSTRAINT monitoring_results_pkey PRIMARY KEY (id);


--
-- Name: user_accounts uk_user_accounts_email; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT uk_user_accounts_email UNIQUE (email);


--
-- Name: webhook_endpoints uka67iu20mii53ndeyq5m6mn31j; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_endpoints
    ADD CONSTRAINT uka67iu20mii53ndeyq5m6mn31j UNIQUE (token_hash);


--
-- Name: user_accounts user_accounts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_accounts
    ADD CONSTRAINT user_accounts_pkey PRIMARY KEY (id);


--
-- Name: user_notifications user_notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_notifications
    ADD CONSTRAINT user_notifications_pkey PRIMARY KEY (id);


--
-- Name: webhook_endpoints webhook_endpoints_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_endpoints
    ADD CONSTRAINT webhook_endpoints_pkey PRIMARY KEY (id);


--
-- Name: webhook_events webhook_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_events
    ADD CONSTRAINT webhook_events_pkey PRIMARY KEY (id);


--
-- Name: webhook_replays webhook_replays_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_replays
    ADD CONSTRAINT webhook_replays_pkey PRIMARY KEY (id);


--
-- Name: idx_execution_request_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_execution_request_time ON public.api_request_executions USING btree (saved_request_id, executed_at);


--
-- Name: idx_incidents_monitor_started; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_incidents_monitor_started ON public.incidents USING btree (monitor_id, started_at);


--
-- Name: idx_incidents_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_incidents_status ON public.incidents USING btree (status);


--
-- Name: idx_monitor_checked_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_monitor_checked_at ON public.monitoring_results USING btree (monitor_id, checked_at);


--
-- Name: idx_notifications_user_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_user_created ON public.user_notifications USING btree (user_id, created_at);


--
-- Name: idx_notifications_user_read; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_user_read ON public.user_notifications USING btree (user_id, read_at);


--
-- Name: idx_replay_event; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_replay_event ON public.webhook_replays USING btree (event_id, replayed_at);


--
-- Name: idx_webhook_event_received; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_webhook_event_received ON public.webhook_events USING btree (endpoint_id, received_at);


--
-- Name: user_notifications fk8w8f5efg3kafntqoso45qtxfe; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_notifications
    ADD CONSTRAINT fk8w8f5efg3kafntqoso45qtxfe FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: incidents fk9djgeuqw405m6x8eappnsv3af; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.incidents
    ADD CONSTRAINT fk9djgeuqw405m6x8eappnsv3af FOREIGN KEY (monitor_id) REFERENCES public.api_monitors(id);


--
-- Name: user_notifications fk9yrol4phvrb5qsmmoj5pnoo9b; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_notifications
    ADD CONSTRAINT fk9yrol4phvrb5qsmmoj5pnoo9b FOREIGN KEY (incident_id) REFERENCES public.incidents(id);


--
-- Name: api_environments fk_api_environments_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_environments
    ADD CONSTRAINT fk_api_environments_user FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: api_monitors fk_api_monitors_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_monitors
    ADD CONSTRAINT fk_api_monitors_user FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: api_request_collections fk_api_request_collections_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_request_collections
    ADD CONSTRAINT fk_api_request_collections_user FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: api_saved_requests fk_api_saved_requests_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_saved_requests
    ADD CONSTRAINT fk_api_saved_requests_user FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: webhook_endpoints fk_webhook_endpoints_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_endpoints
    ADD CONSTRAINT fk_webhook_endpoints_user FOREIGN KEY (user_id) REFERENCES public.user_accounts(id);


--
-- Name: monitoring_results fkarw0uyest52ufbtcnshqwss0; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.monitoring_results
    ADD CONSTRAINT fkarw0uyest52ufbtcnshqwss0 FOREIGN KEY (monitor_id) REFERENCES public.api_monitors(id);


--
-- Name: webhook_replays fkayccie8int15ncivkvfqcwbxt; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_replays
    ADD CONSTRAINT fkayccie8int15ncivkvfqcwbxt FOREIGN KEY (event_id) REFERENCES public.webhook_events(id);


--
-- Name: webhook_events fkd1x73woev4cq6cguy123osiua; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.webhook_events
    ADD CONSTRAINT fkd1x73woev4cq6cguy123osiua FOREIGN KEY (endpoint_id) REFERENCES public.webhook_endpoints(id);


--
-- Name: api_request_executions fkere0cvud2gfoyt169xrbr82e7; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_request_executions
    ADD CONSTRAINT fkere0cvud2gfoyt169xrbr82e7 FOREIGN KEY (saved_request_id) REFERENCES public.api_saved_requests(id);


--
-- Name: api_saved_requests fkguxx6cbxlt0h7xrcp6ig3c08j; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.api_saved_requests
    ADD CONSTRAINT fkguxx6cbxlt0h7xrcp6ig3c08j FOREIGN KEY (collection_id) REFERENCES public.api_request_collections(id);


--
-- PostgreSQL database dump complete
--


