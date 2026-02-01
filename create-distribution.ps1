# Create distribution package for SQL2POJO
# This script creates a ready-to-distribute package with JAR and scripts

param(
    [string]$Version = "1.0.0-SNAPSHOT"
)

$ErrorActionPreference = "Stop"

Write-Host "========================================" -ForegroundColor Cyan
Write-Host "asu-jdbc-simple Distribution Package Creator" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""

$distDir = "distribution"
$fatJar = "target\sql2pojo-$Version-fat.jar"

# 1. Check if Fat JAR exists
if (-not (Test-Path $fatJar)) {
    Write-Host "Error: Fat JAR not found: $fatJar" -ForegroundColor Red
    Write-Host "Please run: .\build.ps1" -ForegroundColor Yellow
    exit 1
}

# 2. Clean and create distribution directory
Write-Host "[1/5] Preparing distribution directory..." -ForegroundColor Yellow
if (Test-Path $distDir) {
    Remove-Item $distDir -Recurse -Force
}
New-Item -ItemType Directory -Path $distDir | Out-Null
Write-Host "      [OK] Directory created" -ForegroundColor Green

# 3. Copy Fat JAR and rename
Write-Host "[2/5] Copying Fat JAR..." -ForegroundColor Yellow
Copy-Item $fatJar "$distDir\sql2pojo.jar"
$jarSize = (Get-Item "$distDir\sql2pojo.jar").Length / 1MB
Write-Host "      [OK] sql2pojo.jar ($([math]::Round($jarSize, 2)) MB)" -ForegroundColor Green

# 4. Copy execution scripts
Write-Host "[3/5] Copying execution scripts..." -ForegroundColor Yellow
Copy-Item "src\main\script\sql2pojo.ps1" $distDir\
Copy-Item "src\main\script\sql2pojo.cmd" $distDir\
Copy-Item "src\main\script\sql2pojo.sh" $distDir\
Write-Host "      [OK] sql2pojo.ps1" -ForegroundColor Green
Write-Host "      [OK] sql2pojo.cmd" -ForegroundColor Green
Write-Host "      [OK] sql2pojo.sh" -ForegroundColor Green

# 5. Create README
Write-Host "[4/5] Creating README..." -ForegroundColor Yellow
$readme = @"
# SQL2POJO $Version - Distribution Package

Generate Java POJOs and JdbcTemplate DAOs from SQL DDL files.

## Requirements

- JDK 25 or later
- PostgreSQL-compatible SQL DDL files

## Quick Start

### Windows PowerShell (Recommended)
``````powershell
.\sql2pojo.ps1 -p com.example
``````

### Windows Command Prompt
``````cmd
sql2pojo.cmd -p com.example
``````

### Linux/Mac
``````bash
chmod +x sql2pojo.sh
./sql2pojo.sh -p com.example
``````

## Usage

### Basic Syntax
``````
sql2pojo [options]
``````

### Required Options
- `-p, --base-package <package>` : Base Java package name

### Optional Options
- `-d, --ddl <dir>` : SQL DDL directory (default: ./src/sqls)
- `-o, --out <dir>` : Output directory (default: ./src/main/java)
- `-m, --model-type <type>` : ANEMIC (default) or RICH
- `-O, --overwrite` : Overwrite existing files
- `-D, --dao` : Generate DAO classes (default: true)
- `-P, --pojo` : Generate POJO classes (default: true)
- `-t, --threads <n>` : Thread count (0 = virtual threads)
- `-h, --help` : Show help

## Examples

### Example 1: Basic Usage (using defaults)
``````powershell
# Uses ./src/sqls as input, ./src/main/java as output
.\sql2pojo.ps1 -p com.mycompany.model
``````

### Example 2: Custom Paths
``````powershell
.\sql2pojo.ps1 -p com.mycompany.model -d C:\project\database\schema -o C:\project\src\generated
``````

### Example 3: Rich Domain Model
``````powershell
# Generate POJOs with built-in CRUD methods
.\sql2pojo.ps1 -p com.mycompany.model -m RICH
``````

### Example 4: Overwrite Existing Files
``````powershell
.\sql2pojo.ps1 -p com.mycompany.model -O
``````

### Example 5: Only Generate POJOs (no DAOs)
``````powershell
.\sql2pojo.ps1 -p com.mycompany.model -P true -D false
``````

## Model Types

### ANEMIC (default)
Traditional data-only POJOs with getters/setters.
Separate DAO classes handle database operations.

**Use when**: Building layered architecture with clear separation of concerns.

### RICH
POJOs with built-in JdbcTemplate and CRUD methods.
Less code, more convenient for simple projects.

**Use when**: Building utility tools, scripts, or small projects.

**Rich model methods**:
- ``save()`` - Insert/update entity
- ``delete()`` - Delete entity by ID
- ``findById(jdbcTemplate, id)`` - Find by primary key (static)
- ``findAll(jdbcTemplate)`` - Find all (static)

## Project Structure

### Input (SQL DDL Files)
``````
your-project/
  src/
    sqls/                   ← Place your SQL files here
      V1__users.sql
      V2__orders.sql
      V3__products.sql
``````

### Output (Generated Java Files)
``````
your-project/
  src/
    main/
      java/
        com/
          mycompany/
            model/
              pojo/
                User.java
                Order.java
                Product.java
              dao/
                UserDao.java
                OrderDao.java
                ProductDao.java
``````

## SQL DDL Format

SQL2POJO supports PostgreSQL-style DDL:

``````sql
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

COMMENT ON COLUMN users.username IS 'User login name';
COMMENT ON COLUMN users.email IS 'User email address';
``````

## Configuration

### JDK Path
Edit the script files to change JDK path:

**sql2pojo.ps1 / sql2pojo.cmd:**
``````
JAVA_HOME=C:\path\to\jdk25
``````

**sql2pojo.sh:**
``````bash
export JAVA_HOME="/path/to/jdk25"
``````

## Troubleshooting

### Error: JAR file not found
Make sure ``sql2pojo.jar`` is in the same directory as the script.

### Error: JDK not found
Install JDK 25 and update ``JAVA_HOME`` in the script.

### Error: No tables generated
Check that:
1. SQL files are in the correct directory
2. SQL files contain valid ``CREATE TABLE`` statements
3. SQL syntax is PostgreSQL-compatible

### PowerShell execution policy error
Run: ``Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass``

Or use CMD version: ``sql2pojo.cmd``

## Support

For issues and documentation, visit:
https://github.com/yourrepo/sql2pojo

## License

[Your License Here]

---
Generated: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')
Version: $Version
"@

Set-Content -Path "$distDir\README.txt" -Value $readme -Encoding UTF8
Write-Host "      [OK] README.txt created" -ForegroundColor Green

# 6. Create zip archive
Write-Host "[5/5] Creating archive..." -ForegroundColor Yellow
$zipFile = "sql2pojo-$Version-dist.zip"
if (Test-Path $zipFile) {
    Remove-Item $zipFile -Force
}
Compress-Archive -Path "$distDir\*" -DestinationPath $zipFile
$zipSize = (Get-Item $zipFile).Length / 1MB
Write-Host "      [OK] $zipFile ($([math]::Round($zipSize, 2)) MB)" -ForegroundColor Green

# Summary
Write-Host ""
Write-Host "========================================" -ForegroundColor Cyan
Write-Host "Distribution Package Created!" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan
Write-Host ""
Write-Host "Package: " -NoNewline; Write-Host $zipFile -ForegroundColor Yellow
Write-Host "Size:    " -NoNewline; Write-Host "$([math]::Round($zipSize, 2)) MB" -ForegroundColor Yellow
Write-Host ""
Write-Host "Contents:" -ForegroundColor White
Write-Host "  - sql2pojo.jar          (Fat JAR with all dependencies)" -ForegroundColor Gray
Write-Host "  - sql2pojo.ps1          (PowerShell script)" -ForegroundColor Gray
Write-Host "  - sql2pojo.cmd          (Windows CMD script)" -ForegroundColor Gray
Write-Host "  - sql2pojo.sh           (Unix/Linux/Mac script)" -ForegroundColor Gray
Write-Host "  - README.txt            (Usage instructions)" -ForegroundColor Gray
Write-Host ""
Write-Host "To test:" -ForegroundColor Yellow
Write-Host "  1. Expand-Archive $zipFile -DestinationPath test-dist" -ForegroundColor White
Write-Host "  2. cd test-dist" -ForegroundColor White
Write-Host "  3. .\sql2pojo.ps1 -p com.example" -ForegroundColor White
Write-Host ""