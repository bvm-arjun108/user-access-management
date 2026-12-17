# Import into Confluence Cloud

Use **pharos-confluence-html-import.zip** for the native HTML import. It contains one space folder, one HTML page and a matching media folder. The HTML includes current API/authentication documentation, complete field tables, the current questions/answers and the ER diagram. It contains no scripts, iframes or credentials.

1. In Confluence, select **Spaces → Import from other tools → HTML**.
2. Upload the ZIP and complete the import wizard. This imports into a new space and requires permission to create spaces; it does not update an existing page.
3. Check the resulting page and image. YAML/JSON/draw.io support files are included, but unsupported media may be ignored; attach the OpenAPI and Postman files manually if needed.

For an existing page, use **confluence-page.storage.xhtml** with the Confluence page API (`body.representation=storage`) or an approved source editor. This version uses native code/expand macros. Do not paste XML into the ordinary editor.

HTML import does not execute Swagger JavaScript or import iframes. Configure the approved OpenAPI viewer using **pharos-ipass.openapi.yaml** after import. Replace the shared/internal gateway URL placeholders before live requests. CSS and code-block formatting may change during native HTML import; all field tables and example text remain in the HTML.

References: [HTML import](https://support.atlassian.com/confluence-cloud/docs/import-data-from-html-to-confluence/), [supported content and ZIP structure](https://support.atlassian.com/confluence-cloud/docs/faq-import-data-from-html-to-confluence/).
