#!/usr/bin/env bash
# audit-endpoints.sh — Verifica @PreAuthorize en todos los Controllers de bpm-backend
# Uso: bash .github/copilot/skills/endpoint-audit/scripts/audit-endpoints.sh

CONTROLLERS_DIR="src/main/java/com/software/bpm_backend/controller"
ISSUES=0

echo "===== FlowGov Backend — Endpoint Security Audit ====="
echo ""

# Buscar métodos de controller sin @PreAuthorize
for file in $(find "$CONTROLLERS_DIR" -name "*.java" -not -path "*/mcp/*"); do
  echo "📁 Auditando: $file"
  
  # Detectar métodos GET/POST/PUT/PATCH/DELETE sin @PreAuthorize en la línea anterior
  grep -n "@GetMapping\|@PostMapping\|@PutMapping\|@PatchMapping\|@DeleteMapping" "$file" | while read -r match; do
    line_num=$(echo "$match" | cut -d: -f1)
    prev_line=$((line_num - 1))
    
    prev_content=$(sed -n "${prev_line}p" "$file")
    
    if ! echo "$prev_content" | grep -q "@PreAuthorize\|@Secured"; then
      method_sig=$(sed -n "${line_num}p" "$file")
      echo "  ⚠️  MISSING @PreAuthorize at line $line_num: $method_sig"
      ISSUES=$((ISSUES + 1))
    fi
  done
done

echo ""
echo "===== MCP Endpoints Check ====="
MCP_FILE="$CONTROLLERS_DIR/mcp/McpController.java"
if [ -f "$MCP_FILE" ]; then
  if grep -q "X-MCP-Api-Key" "$MCP_FILE"; then
    echo "  ✅ McpController validates X-MCP-Api-Key"
  else
    echo "  ❌ CRITICAL: McpController does NOT validate X-MCP-Api-Key!"
    ISSUES=$((ISSUES + 1))
  fi
fi

echo ""
echo "===== Audit Summary ====="
if [ "$ISSUES" -eq 0 ]; then
  echo "  ✅ No issues found. All endpoints are properly secured."
else
  echo "  ❌ Found $ISSUES security issue(s). Please review the above."
fi

exit $ISSUES
