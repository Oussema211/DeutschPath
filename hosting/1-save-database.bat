@echo off
title DeutschPath hosting
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp01-save-database.ps1"
echo.
pause
