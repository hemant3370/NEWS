# NEWS website

Static website for the NEWS Android app, hosted with GitHub Pages.

- Home: https://hemant3370.github.io/NEWS/
- Contact: https://hemant3370.github.io/NEWS/contact/
- Privacy policy: https://hemant3370.github.io/NEWS/privacy-policy/

GitHub Pages source: `gh-pages` branch, `/` (root). No build or dependencies required. `.nojekyll` bypasses Jekyll.

To preview, run `python3 -m http.server 8000` in this branch's checkout. Edit `index.html`, `privacy-policy/index.html`, and `styles.css`, then push to `gh-pages` to deploy.

The privacy policy is based on the Android implementation on master at 5a03327. Review it whenever SDKs or data practices change. Screenshot assets come from the original repository and depict the historical app UI.
