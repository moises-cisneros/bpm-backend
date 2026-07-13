# API Mobile (Flutter)

### GET /api/v1/customers/{id}/processes

- **Controller:** CustomerController.java
- **Method:** getCustomesrProcesses
- **Roles:** `hasRole('ADMIN')`

### GET /api/v1/processes/{id}/status

- **Controller:** ProcessController.java
- **Method:** getProcessStatus
- **Roles:** `Public`

### POST /api/v1/processes

- **Controller:** ProcessController.java
- **Method:** startProcess
- **Roles:** `Public`

### GET /api/v1/tasks/available

- **Controller:** WorkflowController.java
- **Method:** getAvailableTasks
- **Roles:** `Public`

### GET /api/v1/tasks/assigned

- **Controller:** WorkflowController.java
- **Method:** getAssignedTasks
- **Roles:** `Public`

### GET /api/v1/tasks/completed

- **Controller:** WorkflowController.java
- **Method:** getCompletedTasks
- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`

### GET /api/v1/tasks/{taskId}

- **Controller:** WorkflowController.java
- **Method:** getTaskDetail
- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`

### POST /api/v1/tasks/{taskId}/claim

- **Controller:** WorkflowController.java
- **Method:** claimTask
- **Roles:** `Public`

### POST /api/v1/tasks/{taskId}/unclaim

- **Controller:** WorkflowController.java
- **Method:** unclaimTask
- **Roles:** `Public`

### PATCH /api/v1/tasks/{taskId}/complete

- **Controller:** WorkflowController.java
- **Method:** completeTask
- **Roles:** `Public`

### GET /api/v1/tasks/admin/kpi

- **Controller:** WorkflowController.java
- **Method:** getAdminTasksKpi
- **Roles:** `hasAnyRole('FUNCIONARIO', 'ADMIN')`

### POST /api/v1/tasks/{taskId}/reassign

- **Controller:** WorkflowController.java
- **Method:** reassignTask
- **Roles:** `hasRole('ADMIN')`

### GET /api/v1/tasks/pending

- **Controller:** WorkflowController.java
- **Method:** getPendingTasksByUser
- **Roles:** `Public`

### POST /api/v1/tasks/bulk-reassign

- **Controller:** WorkflowController.java
- **Method:** bulkReassign
- **Roles:** `Public`
