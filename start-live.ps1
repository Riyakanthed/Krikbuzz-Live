# Starts Krikbuzz Live backend (built JAR) and frontend (Vite dev server) locally.
# Automatically loads environment variables from .env if present (without printing secret values).

$root = $PSScriptRoot
$envFile = Join-Path $root ".env"

if (Test-Path $envFile) {
    Write-Host "Loading environment variables from .env ..."
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $idx = $line.IndexOf("=")
            if ($idx -gt 0) {
                $key = $line.Substring(0, $idx).Trim()
                $val = $line.Substring($idx + 1).Trim().Trim('"').Trim("'")
                [Environment]::SetEnvironmentVariable($key, $val, "Process")
            }
        }
    }
} else {
    Write-Host "No .env found — copy .env.example to .env to enable live Gemini/Groq/OpenRouter AI and custom secrets." -ForegroundColor Yellow
}

$jar = Join-Path $root "backend\target\krikbuzz-live-backend-1.0.0.jar"
if (-not (Test-Path $jar)) {
    Write-Host "Backend JAR not found at $jar. Run 'mvn -f backend/pom.xml -DskipTests package' first." -ForegroundColor Red
    exit 1
}

$javaExe = if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\java.exe")) { "$env:JAVA_HOME\bin\java.exe" } else { "java" }
Write-Host "Starting Spring Boot backend on http://localhost:8080 ..."
$backend = Start-Process -FilePath $javaExe -ArgumentList "-jar", "`"$jar`"" -WorkingDirectory $root -PassThru

Write-Host "Starting React frontend on http://localhost:5173 ..."
$frontend = Start-Process -FilePath "npm" -ArgumentList "--prefix", "`"$root\frontend`"", "run", "dev" -WorkingDirectory $root -PassThru

Write-Host ""
Write-Host "Krikbuzz Live is starting!" -ForegroundColor Green
Write-Host "  App:     http://localhost:5173"
Write-Host "  Health:  http://localhost:8080/api/health"
Write-Host "Press Ctrl+C to stop both servers."

try {
    Wait-Process -Id $backend.Id, $frontend.Id
} finally {
    if ($backend -and -not $backend.HasExited) { Stop-Process -Id $backend.Id -Force }
    if ($frontend -and -not $frontend.HasExited) { Stop-Process -Id $frontend.Id -Force }
}
