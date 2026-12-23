# CodeRank – Online Code Execution Platform

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-brightgreen?logo=springboot)
![React](https://img.shields.io/badge/React-18-blue?logo=react)
![MySQL](https://img.shields.io/badge/MySQL-8.0-blue?logo=mysql)
![Docker](https://img.shields.io/badge/Docker-Containerized-2496ED?logo=docker)
![JWT](https://img.shields.io/badge/Authentication-JWT-black?logo=jsonwebtokens)

**CodeRank** is a full-stack online code execution platform that allows users to write, execute, and manage programs in multiple programming languages through a web-based coding environment.

It provides an interactive code editor, secure user authentication, Docker-based isolated execution, real-time communication, and execution history.

---

## ✨ Features

- 🔐 **JWT Authentication** – Secure user registration and login.
- 💻 **Monaco Code Editor** – VS Code-style coding experience with syntax highlighting.
- 🐳 **Docker-Based Execution** – Runs programs inside isolated Docker containers.
- 🌐 **Multi-Language Support** – Java, Python, and JavaScript (Node.js).
- ⌨️ **Custom Input Support** – Provide standard input to programs.
- ⚡ **Interactive Execution** – WebSocket-based communication for interactive code execution.
- 📋 **Execution History** – View previously executed programs and their results.
- ⏱️ **Execution Management** – Handles execution results, errors, and timeouts.
- 🛡️ **Isolated Execution** – Separates user program execution from the main application.
- 📱 **Responsive Interface** – Clean and user-friendly coding environment.

---
## 🏗️ System Architecture

```text
┌──────────────────────────────────────────────────────────────┐
│                       React Frontend                         │
│                                                              │
│   Login / Register → Monaco Code Editor → Output Console     │
│                                                              │
│   Language Selector → Input Section → Execution History      │
└──────────────────────────────┬───────────────────────────────┘
                               │
                     HTTP + JWT / WebSocket
                               │
                               ▼
┌──────────────────────────────────────────────────────────────┐
│                    Spring Boot Backend                      │
│                                                              │
│   AuthController             ExecutionController             │
│         │                           │                        │
│    AuthService              ExecutionService                 │
│         │                           │                        │
│   UserRepository             ExecutorFactory                 │
│         │                    ┌──────┼──────┐                  │
│         │                    │      │      │                  │
│         │                 Java   Python  JavaScript           │
│         │                Executor Executor Executor           │
│         │                    └──────┼──────┘                  │
│         │                           │                        │
│         │              AbstractDockerExecutor                │
│         │                           │                        │
│         └───────────────────────────┘                        │
└──────────────────────────────┬───────────────────────────────┘
                               │
                     ProcessBuilder → Docker CLI
                               │
                               ▼
┌──────────────────────────────────────────────────────────────┐
│                Docker Containers (Per Execution)             │
│                                                              │
│       Java 21       Python 3.11       Node.js 20              │
│                                                              │
│           Isolated Code Execution Environments               │
└──────────────────────────────┬───────────────────────────────┘
                               │
                       Execution Results
                               │
                               ▼
┌──────────────────────────────────────────────────────────────┐
│                       MySQL Database                         │
│                                                              │
│              Users Table       Executions Table              │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```
---

## 🛠️ Technology Stack

### Frontend

| Technology | Purpose |
|---|---|
| React.js | User interface |
| JavaScript | Frontend programming |
| Vite | Development server and build tool |
| Tailwind CSS | Styling |
| Monaco Editor | Code editor |
| Axios | HTTP requests |
| React Router DOM | Application navigation |
| React Hot Toast | Notifications |
| Lucide React | Icons |

### Backend

| Technology | Purpose |
|---|---|
| Java 21 | Backend programming |
| Spring Boot | Backend framework |
| Spring Security | Authentication and security |
| JWT | Token-based authentication |
| Spring Data JPA | Database operations |
| Hibernate | ORM |
| MySQL | Relational database |
| Maven | Dependency management and build |
| WebSocket | Interactive communication |

### Code Execution

| Technology | Purpose |
|---|---|
| Docker | Isolated execution environments |
| Eclipse Temurin 21 | Java execution image |
| Python 3.11 | Python execution image |
| Node.js 20 | JavaScript execution image |

---

## 📁 Project Structure

```text
CodeRank/
│
├── backend/
│   └── coderank-backend-final/
│       │
│       ├── docker/
│       │   └── python/                 # Custom Python Docker image files
│       │
│       ├── src/
│       │   └── main/
│       │       ├── java/
│       │       │   └── com/
│       │       │       └── coderank/
│       │       │           │
│       │       │           ├── config/
│       │       │           ├── controller/
│       │       │           ├── dto/
│       │       │           ├── enums/
│       │       │           ├── exception/
│       │       │           ├── executor/
│       │       │           ├── factory/
│       │       │           ├── model/
│       │       │           ├── repository/
│       │       │           ├── security/
│       │       │           ├── service/
│       │       │           ├── util/
│       │       │           └── websocket/
│       │       │
│       │       └── resources/
│       │           └── application.properties
│       │
│       └── pom.xml
│
├── frontend/
│   └── coderank-frontend-final/
│       │
│       ├── public/
│       │
│       ├── src/
│       │   ├── components/
│       │   │   ├── common/
│       │   │   │   └── Navbar.jsx
│       │   │   ├── editor/
│       │   │   │   ├── CodeEditor.jsx
│       │   │   │   └── LanguageSelector.jsx
│       │   │   ├── history/
│       │   │   │   └── ExecutionHistory.jsx
│       │   │   └── output/
│       │   │       └── OutputConsole.jsx
│       │   │
│       │   ├── context/
│       │   │   └── AuthContext.jsx
│       │   │
│       │   ├── pages/
│       │   │   ├── DashboardPage.jsx
│       │   │   ├── LoginPage.jsx
│       │   │   └── RegisterPage.jsx
│       │   │
│       │   ├── routes/
│       │   │   └── ProtectedRoute.jsx
│       │   │
│       │   ├── services/
│       │   │   ├── api.js
│       │   │   └── executionSocket.js
│       │   │
│       │   ├── App.jsx
│       │   ├── main.jsx
│       │   └── index.css
│       │
│       ├── Dockerfile
│       ├── index.html
│       ├── vite.config.js
│       ├── tailwind.config.js
│       ├── postcss.config.js
│       ├── package.json
│       └── package-lock.json
│
└── .gitignore
```

---

## 🚀 Getting Started

### Prerequisites

Install the following tools before running the application.

| Tool | Version |
|---|---|
| Java JDK | 21 |
| Maven | 3.9+ |
| Node.js | 20+ |
| MySQL | 8.0 |
| Docker Desktop | Latest |
| Git | Latest |

### 1. Clone the Repository

```bash
git clone https://github.com/Hiremath-Prajwal/CodeRankApp.git
```

Navigate to the project:

```bash
cd CodeRankApp
```

### 2. Database Configuration

Start MySQL and create the database:

```sql
CREATE DATABASE coderank;
```

Open:

```text
backend/coderank-backend-final/src/main/resources/application.properties
```

Configure your database credentials and other required application settings.

Example:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/coderank
spring.datasource.username=root
spring.datasource.password=YOUR_MYSQL_PASSWORD
```

Use your actual application properties for the remaining configuration, including JWT and Docker execution settings.

**Important:** Never upload real database passwords, JWT secrets, or other credentials to GitHub.

### 3. Docker Setup

Start Docker Desktop and make sure the Docker engine is running.

CodeRank uses three execution images:

| Language | Docker Image |
|---|---|
| Java | eclipse-temurin:21-jdk |
| Python | coderank/python:3.11 |
| JavaScript | node:20-alpine |

Build or pull the required images according to your Docker configuration.

Verify available images:

```bash
docker images
```

Verify Docker is running:

```bash
docker info
```

### 4. Run the Backend

Open a terminal in the backend directory:

```bash
cd backend/coderank-backend-final
```

Run the Spring Boot application:

```bash
mvn spring-boot:run
```

Alternatively, import the backend folder as an existing Maven project in IntelliJ IDEA or Spring Tool Suite and run the main Spring Boot application class.

Backend default address:

```text
http://localhost:8080
```

### 5. Run the Frontend

Open another terminal from the project root:

```bash
cd frontend/coderank-frontend-final
```

Install dependencies:

```bash
npm install
```

Start the development server:

```bash
npm run dev
```

Frontend default address:

```text
http://localhost:5173
```

Open the frontend URL in your browser to access CodeRank.

---

## 🐳 Docker Execution

CodeRank uses Docker to execute programs in separate containers.

### Supported Languages

| Language | Runtime |
|---|---|
| Java | Java 21 |
| Python | Python 3.11 |
| JavaScript | Node.js 20 |

### Docker Commands

View available Docker images:

```bash
docker images
```

Check running containers:

```bash
docker ps
```

Check all containers:

```bash
docker ps -a
```

Remove a stopped container:

```bash
docker rm CONTAINER_ID
```

The backend communicates with Docker to manage code execution. Docker must be running and accessible to the backend process.

---

## 🔐 Authentication

CodeRank uses JWT-based authentication.

Authentication features include:

- User registration.
- User login.
- Token generation.
- Token-based authorization.
- Protected frontend routes.
- Authenticated backend requests.

The frontend uses a shared authentication context to manage authentication state.

---

## ⚡ Interactive Code Execution

CodeRank supports interactive execution through WebSocket communication.

The execution workflow:

1. The user selects a programming language.
2. The user writes code in Monaco Editor.
3. The user provides input when required.
4. The frontend communicates with the backend.
5. The backend selects the appropriate language executor.
6. Docker runs the program inside its execution container.
7. Execution output and errors are communicated back to the frontend.
8. Execution information can be stored in the database and displayed in execution history.

---

## 🧩 Design Patterns

The backend uses several design patterns to organize code execution.

| Design Pattern | Implementation | Purpose |
|---|---|---|
| Strategy | CodeExecutor | Common execution interface for different languages |
| Factory | ExecutorFactory | Selects the appropriate executor |
| Template Method | AbstractDockerExecutor | Shares common Docker execution logic |
| Repository | Spring Data repositories | Database access abstraction |

These patterns make the execution architecture easier to maintain and extend.

---

## 📂 Important Configuration Files

| File | Purpose |
|---|---|
| `backend/coderank-backend-final/pom.xml` | Backend dependencies |
| `backend/coderank-backend-final/src/main/resources/application.properties` | Backend configuration |
| `frontend/coderank-frontend-final/package.json` | Frontend dependencies and scripts |
| `frontend/coderank-frontend-final/vite.config.js` | Vite configuration |
| `frontend/coderank-frontend-final/Dockerfile` | Frontend Docker configuration |
| `.gitignore` | Excludes unnecessary files from Git |

---

## 🔒 Security Considerations

- JWT-based authentication for protected operations.
- Docker-based execution isolation.
- Database credentials maintained outside public source code.
- Execution resource and timeout controls configured through the backend.
- Separate execution environments for supported programming languages.

---

## 🔮 Future Improvements

- [ ] Support additional programming languages such as C++, Go and Rust.
- [ ] Coding challenges and problem-solving environment.
- [ ] Automated test-case evaluation.
- [ ] Leaderboard and user performance tracking.
- [ ] Code sharing through unique links.
- [ ] Admin dashboard and usage analytics.
- [ ] Collaborative coding environment.

---

## 👨‍💻 Author

**Prajwal R Hiremath**

- GitHub: [Hiremath-Prajwal](https://github.com/Hiremath-Prajwal)
- Project: [CodeRankApp](https://github.com/Hiremath-Prajwal/CodeRankApp)

---

## 🙏 Acknowledgements

- [React](https://react.dev/)
- [Spring Boot](https://spring.io/projects/spring-boot)
- [Monaco Editor](https://microsoft.github.io/monaco-editor/)
- [Docker](https://www.docker.com/)
- [MySQL](https://www.mysql.com/)
- [Tailwind CSS](https://tailwindcss.com/)

---

**CodeRank – Write. Execute. Learn.**
