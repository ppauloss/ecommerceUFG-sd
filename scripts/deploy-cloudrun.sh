#!/usr/bin/env bash
set -euo pipefail

# Script de build, publicaÃ§Ã£o no Artifact Registry e deploy no Google Cloud Run
# Execute na raiz do repositÃ³rio dentro do Google Cloud Shell.
#
# Antes de rodar, defina no terminal:
#   export PROJECT_ID="smiling-basis-506821-h3"
#   export REGION="us-central1"
#   export REPOSITORY="ecommerce-sd"
#   export TAG="v1"
#   export CLOUDSQL_INSTANCE="${PROJECT_ID}:${REGION}:bancoufg"
#   export DB_PASSWORD='SUA_SENHA_DO_POSTGRES'

: "${PROJECT_ID:?Defina PROJECT_ID}"
: "${DB_PASSWORD:?Defina DB_PASSWORD}"
REGION="${REGION:-us-central1}"
REPOSITORY="${REPOSITORY:-ecommerce-sd}"
TAG="${TAG:-v1}"
CLOUDSQL_INSTANCE="${CLOUDSQL_INSTANCE:-${PROJECT_ID}:${REGION}:bancoufg}"
REGISTRY="${REGION}-docker.pkg.dev/${PROJECT_ID}/${REPOSITORY}"
DB_URL="jdbc:postgresql:///postgres?cloudSqlInstance=${CLOUDSQL_INSTANCE}&socketFactory=com.google.cloud.sql.postgres.SocketFactory"

echo "=== 1. Habilitando APIs necessÃ¡rias no GCP ==="
gcloud services enable artifactregistry.googleapis.com run.googleapis.com sqladmin.googleapis.com \
  --project="$PROJECT_ID" --quiet

echo "=== 2. Criando repositÃ³rio no Artifact Registry (se nÃ£o existir) ==="
if ! gcloud artifacts repositories describe "$REPOSITORY" \
    --location="$REGION" --project="$PROJECT_ID" --quiet >/dev/null 2>&1; then
  gcloud artifacts repositories create "$REPOSITORY" \
    --repository-format=docker \
    --location="$REGION" \
    --project="$PROJECT_ID" \
    --description="Imagens Docker do TechStore E-Commerce Distribuido" \
    --quiet
else
  echo "RepositÃ³rio '${REPOSITORY}' jÃ¡ existe em ${REGION}."
fi

echo "=== 3. Autenticando Docker no Artifact Registry ==="
gcloud auth configure-docker "${REGION}-docker.pkg.dev" --quiet

echo "=== 4. Build (linux/amd64) e Push das 4 imagens ==="
for SERVICO in estoque-service pedido-service api-gateway frontend; do
  echo ">>> Construindo ${SERVICO}:${TAG}..."
  docker build --platform linux/amd64 -f "${SERVICO}/Dockerfile" -t "${REGISTRY}/${SERVICO}:${TAG}" .
  echo ">>> Publicando ${SERVICO}:${TAG}..."
  docker push "${REGISTRY}/${SERVICO}:${TAG}"
done

echo "=== 5. Deploy do estoque-service no Cloud Run (gRPC + HTTP/2 + Cloud SQL) ==="
gcloud run deploy estoque-service \
  --image="${REGISTRY}/estoque-service:${TAG}" \
  --region="$REGION" \
  --project="$PROJECT_ID" \
  --platform=managed \
  --allow-unauthenticated \
  --use-http2 \
  --add-cloudsql-instances="$CLOUDSQL_INSTANCE" \
  --set-env-vars="^@^DB_URL=${DB_URL}@DB_USER=postgres@DB_PASSWORD=${DB_PASSWORD}@SIMULAR_QUEDA=false" \
  --quiet

ESTOQUE_HOST=$(gcloud run services describe estoque-service --region="$REGION" --project="$PROJECT_ID" --format='value(status.url)' | sed 's|https://||')
echo ">>> estoque-service disponÃ­vel em: https://${ESTOQUE_HOST}"

echo "=== 6. Deploy do pedido-service no Cloud Run (gRPC + HTTP/2 + Cloud SQL + Retry/Fallback) ==="
gcloud run deploy pedido-service \
  --image="${REGISTRY}/pedido-service:${TAG}" \
  --region="$REGION" \
  --project="$PROJECT_ID" \
  --platform=managed \
  --allow-unauthenticated \
  --use-http2 \
  --add-cloudsql-instances="$CLOUDSQL_INSTANCE" \
  --set-env-vars="^@^DB_URL=${DB_URL}@DB_USER=postgres@DB_PASSWORD=${DB_PASSWORD}@ESTOQUE_GRPC_TARGET=${ESTOQUE_HOST}:443@ESTOQUE_GRPC_SSL=true@RETRY_MAX_TENTATIVAS=3@RETRY_BACKOFF_MS=500" \
  --quiet

PEDIDO_HOST=$(gcloud run services describe pedido-service --region="$REGION" --project="$PROJECT_ID" --format='value(status.url)' | sed 's|https://||')
echo ">>> pedido-service disponÃ­vel em: https://${PEDIDO_HOST}"

echo "=== 7. Deploy do api-gateway no Cloud Run (REST/JSON + JWT + Retry gRPC) ==="
gcloud run deploy api-gateway \
  --image="${REGISTRY}/api-gateway:${TAG}" \
  --region="$REGION" \
  --project="$PROJECT_ID" \
  --platform=managed \
  --allow-unauthenticated \
  --set-env-vars="^@^PEDIDO_GRPC_TARGET=${PEDIDO_HOST}:443@PEDIDO_GRPC_SSL=true@ESTOQUE_GRPC_TARGET=${ESTOQUE_HOST}:443@ESTOQUE_GRPC_SSL=true@APP_USERNAME=aluno@APP_PASSWORD=123456@RETRY_MAX_TENTATIVAS=3@RETRY_BACKOFF_MS=500" \
  --quiet

GATEWAY_URL=$(gcloud run services describe api-gateway --region="$REGION" --project="$PROJECT_ID" --format='value(status.url)')
echo ">>> api-gateway disponÃ­vel em: ${GATEWAY_URL}"

echo "=== 8. Deploy do frontend no Cloud Run (Loja Web HTTPS) ==="
gcloud run deploy frontend \
  --image="${REGISTRY}/frontend:${TAG}" \
  --region="$REGION" \
  --project="$PROJECT_ID" \
  --platform=managed \
  --allow-unauthenticated \
  --set-env-vars="^@^GATEWAY_URL=${GATEWAY_URL}" \
  --quiet

FRONTEND_URL=$(gcloud run services describe frontend --region="$REGION" --project="$PROJECT_ID" --format='value(status.url)')

echo ""
echo "================================================================"
echo "DEPLOY CONCLUIDO NO GOOGLE CLOUD RUN!"
echo "Frontend (Loja):  ${FRONTEND_URL}"
echo "API Gateway:      ${GATEWAY_URL}"
echo "Pedido Service:   https://${PEDIDO_HOST}"
echo "Estoque Service:  https://${ESTOQUE_HOST}"
echo "================================================================"
