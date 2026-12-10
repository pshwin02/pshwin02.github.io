@echo off
rem Daily run. Register this file in Windows Task Scheduler.
cd /d "%~dp0"
set PYTHONUTF8=1
python collect.py
python collect.py --report
