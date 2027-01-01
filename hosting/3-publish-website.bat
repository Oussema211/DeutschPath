@echo off
title DeutschPath hosting
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp03-publish-website.ps1"
echo.
pause
