"use strict";

const toggle = document.querySelector("#screen-share");
const status = document.querySelector("#status");
const warningToggle = document.querySelector("#warning");
const warningStatus = document.querySelector("#warning-status");
const installWarning = document.querySelector("#install-warning");
const moduleCommand = "/data/adb/ksu/bin/busybox sh /data/adb/modules/personal_settings/";
let callbackId = 0;
let savedValue;
let warningValue;

function runModuleCommand(script, args) {
  return new Promise((resolve, reject) => {
    const callback = `personalSettingsResult${++callbackId}`;
    const cleanup = () => {
      clearTimeout(timeout);
      delete window[callback];
    };
    const timeout = setTimeout(() => {
      cleanup();
      reject(new Error("KernelSU timeout"));
    }, 8000);

    window[callback] = (exitCode, stdout) => {
      cleanup();
      if (exitCode !== 0) {
        reject(new Error("Settings command failed"));
        return;
      }
      resolve(stdout.trim());
    };

    try {
      window.ksu.exec(`${moduleCommand}${script} ${args}`, callback);
    } catch (error) {
      cleanup();
      reject(error);
    }
  });
}

async function updateSetting(args) {
  const reading = args === "get";
  toggle.disabled = true;
  status.removeAttribute("data-error");
  status.textContent = reading ? "正在读取设置…" : "正在保存…";

  try {
    const value = await runModuleCommand("settings.sh", args);
    if (value !== "0" && value !== "1") throw new Error("Invalid notification setting");
    savedValue = value === "1";
    status.textContent = savedValue ? "已开启" : "已关闭";
  } catch {
    status.setAttribute("data-error", "");
    status.textContent = reading ? "无法读取设置，请重新打开模块界面。" : "保存失败，请重试。";
  } finally {
    if (savedValue !== undefined) {
      toggle.checked = savedValue;
      toggle.disabled = false;
    }
  }
}

const warningMessages = {
  missing: "先安装弹窗组件，再到 LSPosed 启用「安全服务」作用域。",
  unsupported: "当前安全服务版本尚未适配。",
  "0": "已关闭",
  "1": "已开启。启用 LSPosed 作用域后生效。"
};

async function updateWarning(args) {
  warningToggle.disabled = true;
  installWarning.disabled = true;
  warningStatus.removeAttribute("data-error");
  warningStatus.textContent = args === "install" ? "正在安装组件…" : "正在读取设置…";

  try {
    const value = await runModuleCommand("warning.sh", args);
    if (!Object.hasOwn(warningMessages, value)) throw new Error("Invalid warning setting");
    warningValue = value;
    warningStatus.textContent = args === "install"
      ? "组件已安装。请到 LSPosed 启用它，勾选「安全服务」并重启手机。"
      : warningMessages[value];
  } catch {
    warningStatus.setAttribute("data-error", "");
    warningStatus.textContent = args === "install" ? "安装失败，请重试。" : "操作失败，请重试或重新打开模块界面。";
  } finally {
    warningToggle.checked = warningValue === "1";
    warningToggle.disabled = warningValue !== "0" && warningValue !== "1";
    installWarning.hidden = warningValue !== "missing";
    installWarning.disabled = false;
  }
}

toggle.addEventListener("change", () => updateSetting(toggle.checked ? "set 1" : "set 0"));
warningToggle.addEventListener("change", () => updateWarning(warningToggle.checked ? "set 1" : "set 0"));
installWarning.addEventListener("click", () => updateWarning("install"));
updateSetting("get");
updateWarning("get");
