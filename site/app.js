"use strict";
// Without this script every step and every requirement is shown.
const buttons = [];
const panels = [...document.querySelectorAll(".panel")];
for (const link of document.querySelectorAll(".steps a")) {
  const button = document.createElement("button");
  button.type = "button";
  button.textContent = link.textContent;
  button.addEventListener("click", () => show(buttons.indexOf(button)));
  link.replaceWith(button);
  buttons.push(button);
}
function show(index) {
  buttons.forEach((b, i) => b.setAttribute("aria-pressed", String(i === index)));
  panels.forEach((p, i) => { p.hidden = i !== index; });
}
show(0);

const form = document.querySelector(".filters");
const cards = [...document.querySelectorAll(".req")];
function filter() {
  const area = form.elements.area.value;
  const status = form.elements.status.value;
  let count = 0;
  for (const card of cards) {
    card.hidden = (area !== "" && card.dataset.area !== area) || (status !== "" && card.dataset.status !== status);
    if (!card.hidden) count += 1;
  }
  document.getElementById("shown").textContent = `Showing ${count} of ${cards.length}`;
}
form.hidden = false;
form.addEventListener("change", filter);
form.addEventListener("submit", (event) => event.preventDefault());
filter();
