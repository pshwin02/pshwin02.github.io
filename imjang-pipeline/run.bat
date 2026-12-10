@echo off
chcp 65001 >nul
set PYTHONUTF8=1
cd /d "%~dp0"
title 임장 영상 자동 편집기
python imjang.py --watch
pause
