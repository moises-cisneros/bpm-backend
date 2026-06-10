#!/usr/bin/env bash
# check-mcp-security.sh — Verifica que los endpoints MCP validen X-MCP-Api-Key

MCP_CONTROLLER="src/main/java/com/software/bpm_backend/controller/mcp/McpController.java"
if [ -f "$MCP_CONTROLLER" ]; then
  if grep -q "X-MCP-Api-Key" "$MCP_CONTROLLER"; then
    echo "✅ MCP security header present"
    exit 0
  else
    echo "❌ CRITICAL: X-MCP-Api-Key not validated in McpController"
    exit 1
  fi
else
  echo "⚠️ McpController not found. Skipping."
  exit 0
fi
