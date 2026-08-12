# Docker 构建与部署

本目录集中保存后端 Docker 镜像构建和生产部署资产。

```text
deployment/docker/
├── Dockerfile.gateway
├── Dockerfile.user-service
├── Dockerfile.book-service
├── Dockerfile.search-service
├── Dockerfile.ai-service
├── Dockerfile.*.dockerignore  # 每个镜像独立限制构建上下文
├── docker-compose.prod.yml
├── build-x86.sh
├── deploy.sh
└── artifacts/                 # 本地镜像包，不提交 Git
```

所有命令均可在仓库根目录执行：

```bash
# 编译项目、构建 linux/amd64 镜像并导出镜像包
./deployment/docker/build-x86.sh

# 部署前后端
./deployment/docker/deploy.sh

# 只部署后端
./deployment/docker/deploy.sh --backend

# 校验 Compose 文件
docker compose -f deployment/docker/docker-compose.prod.yml config
```

构建脚本始终使用仓库根目录作为 Docker build context。生成的后端镜像包位于：

```text
deployment/docker/artifacts/turtle-images.tar
```
