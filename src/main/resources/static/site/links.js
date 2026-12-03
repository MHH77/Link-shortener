function submit(formId, outputId, action) {
    const form = document.getElementById(formId);
    const output = document.getElementById(outputId);
    form.addEventListener("submit", async event => {
        event.preventDefault();
        const button = form.querySelector("button");
        button.disabled = true;
        output.textContent = "Sending…";
        try {
            output.textContent = await action(new FormData(form));
        } catch (error) {
            output.textContent = error.message;
        } finally {
            button.disabled = false;
        }
    });
}

async function check(response) {
    if (response.ok) return response;
    if (response.status === 429) throw new Error("Too many requests. Try again in " + response.headers.get("Retry-After") + " seconds.");
    const detail = await response.json().catch(() => ({}));
    throw new Error(detail.message || "Request failed (HTTP " + response.status + ").");
}

submit("create", "created", async fields => {
    const payload = { originalUrl: fields.get("destination").trim() };
    if (fields.get("alias")) payload.alias = fields.get("alias");
    const response = await check(await fetch("/api/v1/urls", {
        method: "POST", headers: {"Content-Type": "application/json"}, body: JSON.stringify(payload)
    }));
    const link = await response.json();
    return link.shortUrl + "\nSave this private management token now to edit or delete the link:\n" + response.headers.get("X-Management-Token");
});

submit("report", "reported", async fields => {
    await check(await fetch("/api/v1/urls/" + encodeURIComponent(fields.get("code").trim()) + "/reports", {method: "POST"}));
    return "Report submitted for review.";
});

const manageForm = document.getElementById("manage");
const editFields = document.getElementById("edit-fields");
function toggleEditFields() {
    editFields.disabled = editFields.hidden = manageForm.elements.action.value !== "edit";
}
manageForm.elements.action.addEventListener("change", toggleEditFields);
toggleEditFields();

submit("manage", "managed", async fields => {
    const code = fields.get("code");
    const path = "/api/v1/urls/" + encodeURIComponent(code);
    const options = {headers: {"X-Management-Token": fields.get("token")}, redirect: "error", cache: "no-store"};
    switch (fields.get("action")) {
        case "analytics": {
            const response = await check(await fetch(path + "/analytics", options));
            const days = await response.json();
            return days.length ? days.map(row => row.day + ": " + row.clicks).join("\n") : "No clicks in the last 30 UTC days.";
        }
        case "edit": {
            const payload = {};
            if (fields.get("destination")) payload.originalUrl = fields.get("destination").trim();
            if (fields.get("expiry")) payload.expirationDate = new Date(fields.get("expiry")).toISOString();
            if (fields.has("clearExpiry")) payload.clearExpiration = true;
            if (!Object.keys(payload).length) throw new Error("Enter a change first.");
            if (payload.expirationDate && payload.clearExpiration) throw new Error("Choose a new expiry or remove it.");
            options.headers["Content-Type"] = "application/json";
            await check(await fetch(path, {...options, method: "PATCH", body: JSON.stringify(payload)}));
            return "Link updated.";
        }
        case "rotate": {
            if (!window.confirm("Replace the token for " + code + "? The current token will stop working.")) return "Cancelled.";
            const response = await check(await fetch(path + "/management-token", {...options, method: "POST"}));
            const replacement = response.headers.get("X-Management-Token");
            manageForm.elements.token.value = replacement;
            return "Save your new private management token now:\n" + replacement;
        }
        case "delete":
            if (!window.confirm("Permanently delete " + code + " and its click history?")) return "Cancelled.";
            await check(await fetch(path, {...options, method: "DELETE"}));
            manageForm.reset();
            toggleEditFields();
            return "Link deleted.";
    }
});
