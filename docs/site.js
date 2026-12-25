const panel = document.querySelector(".panel");
for (const button of document.querySelectorAll(".switch button")) {
  button.addEventListener("click", () => {
    panel.classList.toggle("translated", button.dataset.show === "english");
    for (const other of document.querySelectorAll(".switch button")) other.setAttribute("aria-pressed", String(other === button));
  });
}

const { supportUrl, adClient, adSlot } = window.SITE ?? {};
if (supportUrl) {
  document.querySelector("#support a").href = supportUrl;
  document.querySelector("#support").hidden = false;
}
if (adClient && adSlot) {
  const space = document.querySelector("#ad");
  const ad = Object.assign(document.createElement("ins"), { className: "adsbygoogle" });
  Object.assign(ad.dataset, { adClient, adSlot, adFormat: "horizontal", fullWidthResponsive: "true" });
  ad.style.display = "block";
  space.append(ad);
  space.hidden = false;
  const script = Object.assign(document.createElement("script"), {
    async: true, crossOrigin: "anonymous",
    src: "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=" + encodeURIComponent(adClient),
  });
  document.head.append(script);
  (window.adsbygoogle = window.adsbygoogle || []).push({});
}
