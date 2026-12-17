# Local stack shortcuts. On Windows without make, use infra/stack.ps1 instead (same commands).
#
#   make up               start the stack in the background
#   make up KIBANA=1      ...plus Kibana
#   make down             stop the stack, keep the data
#   make reset            stop the stack and delete all data (volumes)
#   make logs             follow the logs of every service
#   make logs S=kafka     follow the logs of one service

COMPOSE := docker compose -f infra/docker-compose.yml
# Include Kibana in down, reset and logs so it is never left running.
ALL     := $(COMPOSE) --profile kibana

.DEFAULT_GOAL := help
.PHONY: help up down reset logs

help:
	@echo "make up [KIBANA=1] | make down | make reset | make logs [S=<service>]"

up:
	$(if $(KIBANA),$(ALL),$(COMPOSE)) up -d --wait --wait-timeout 120

down:
	$(ALL) down

reset:
	$(ALL) down --volumes --remove-orphans

logs:
	$(ALL) logs -f --tail=100 $(S)
