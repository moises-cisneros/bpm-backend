#!/usr/bin/env bash
# audit-endpoints.sh — Verifica @PreAuthorize en todos los Controllers de bpm-backend
# Uso: bash .github/copilot/skills/endpoint-audit/scripts/audit-endpoints.sh

CONTROLLERS_DIR="src/main/java/com/software/bpm_backend"
ISSUES_FILE=$(mktemp)
echo "0" > "$ISSUES_FILE"

# Endpoints públicos que no requieren @PreAuthorize (están permitidos en SecurityConfig)
PUBLIC_ENDPOINTS="@PostMapping(\"/login\")\|@PostMapping(\"/register\")\|@PostMapping(\"/refresh\")\|@PostMapping(\"/logout\")"

echo "===== FlowGov Backend — Endpoint Security Audit ====="
echo ""

# Buscar métodos de controller sin @PreAuthorize (ventana de 5 líneas)
# Excluye McpController: se protege por X-MCP-Api-Key (ADR-005), no por JWT
for file in $(find "$CONTROLLERS_DIR" -name "*Controller.java" -path "*/web/*" ! -name "McpController.java"); do
  echo "📁 Auditando: $file"

  while IFS=: read -r line_num rest; do
    mapping_content=$(sed -n "${line_num}p" "$file")

    # Saltar endpoints públicos conocidos
    if echo "$mapping_content" | grep -q "$PUBLIC_ENDPOINTS"; then
      continue
    fi

    # Buscar @PreAuthorize en las 5 líneas anteriores y 2 posteriores al @*Mapping
    # (Java permite cualquier orden de anotaciones)
    window_start=$((line_num - 5))
    window_end=$((line_num + 2))
    if [ "$window_start" -lt 1 ]; then window_start=1; fi
    total_lines=$(wc -l < "$file")
    if [ "$window_end" -gt "$total_lines" ]; then window_end=$total_lines; fi

    context=$(sed -n "${window_start},${window_end}p" "$file")

    if ! echo "$context" | grep -q "@PreAuthorize\|@Secured"; then
      echo "  ⚠️  MISSING @PreAuthorize at line ${line_num}: ${mapping_content}"
      count=$(cat "$ISSUES_FILE")
      echo $((count + 1)) > "$ISSUES_FILE"
    fi
  done < <(grep -n "@GetMapping\|@PostMapping\|@PutMapping\|@PatchMapping\|@DeleteMapping" "$file")
done

echo ""
echo "===== MCP Endpoints Check ====="
MCP_FILE=$(find "$CONTROLLERS_DIR" -name "McpController.java" | head -1)
if [ -f "$MCP_FILE" ]; then
  if grep -q "X-MCP-Api-Key" "$MCP_FILE"; then
    echo "  ✅ McpController validates X-MCP-Api-Key"
  else
    echo "  ❌ CRITICAL: McpController does NOT validate X-MCP-Api-Key!"
    count=$(cat "$ISSUES_FILE")
    echo $((count + 1)) > "$ISSUES_FILE"
  fi
else
  echo "  ⚠️  McpController.java not found"
fi

ISSUES=$(cat "$ISSUES_FILE")
rm -f "$ISSUES_FILE"

echo ""
echo "===== Audit Summary ====="
if [ "$ISSUES" -eq 0 ]; then
  echo "  ✅ No issues found. All endpoints are properly secured."
else
  echo "  ❌ Found $ISSUES security issue(s). Please review the above."
fi

exit "$ISSUES"
