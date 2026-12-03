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
