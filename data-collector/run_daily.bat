@echo off
rem Daily run. Windows Task Scheduler starts this file.
rem Sunday: --deep (re-fetch last 12 months to catch late cancellations).
cd /d "%~dp0"
set PYTHONUTF8=1
for /f %%d in ('powershell -NoProfile -Command "(Get-Date).DayOfWeek.value__"') do set DOW=%%d
if "%DOW%"=="0" (
  python collect.py --deep
) else (
  python collect.py
)
python report.py
