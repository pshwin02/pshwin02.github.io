@echo off
chcp 65001 >nul
cd /d "%~dp0"
title 매물 사진 쇼츠
python listing.py --watch
pause
