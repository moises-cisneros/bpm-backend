# API AI & MCP

### GET /api/onlyoffice/config

- **Controller:** OnlyOfficeController.java
- **Method:** getConfig
- **Roles:** `Public`

### POST /api/webhooks/onlyoffice

- **Controller:** OnlyOfficeWebhookController.java
- **Method:** handleCallback
- **Roles:** `Public`

### POST /api/mcp/tools/{toolName}

- **Controller:** McpController.java
- **Method:** executeTool
- **Roles:** `Public`
