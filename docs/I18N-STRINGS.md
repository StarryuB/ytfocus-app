# String table

Every string the app shows or speaks, in every language it ships. Generated from
`app/src/main/res/values*/strings.xml` by `tools/i18n-table.py`; `tools/i18n-table-test.js` fails when
this file is out of date, so it is never edited by hand.

Languages come from `Languages.all` (`app/src/main/java/com/ytfocus/app/Languages.kt`): `en`, `vi`, `es`.
232 rows. A plural row is the longest of its quantities, which is the worst case for a column.

| key | en | vi | es | chars en / vi / es |
|---|---|---|---|---|
| a11y_collapsed | collapsed | đã thu gọn | contraído | 9 / 10 / 9 |
| a11y_expanded | expanded | đã mở rộng | expandido | 8 / 10 / 9 |
| alert_browser_text | YTFocus needs Chrome or Cromite and found none. The filter is off. Tap to try again. | YTFocus cần Chrome hoặc Cromite nhưng không tìm thấy. Bộ lọc đang tắt. Chạm để thử lại. | YTFocus necesita Chrome o Cromite y no encontró ninguno. El filtro está desactivado. Toca para volver a intentarlo. | 84 / 87 / 115 |
| alert_browser_title | No supported browser | Thiếu trình duyệt | Ningún navegador compatible | 20 / 17 / 27 |
| alert_consent_text | Android reset the VPN permission. Tap to turn the filter back on. | Android đã đặt lại quyền VPN. Chạm để bật lại bộ lọc. | Android restableció el permiso de VPN. Toca para volver a activar el filtro. | 65 / 53 / 76 |
| alert_consent_title | Turn YTFocus back on | Bật lại YTFocus | Vuelve a activar YTFocus | 20 / 15 / 24 |
| alert_ipv6_text | This network has only IPv6, so YouTube may not load while the filter is on. Switch to a network with IPv4. | Mạng này chỉ có IPv6 nên YouTube có thể không tải được khi bật bộ lọc. Hãy đổi sang mạng có IPv4. | Esta red solo tiene IPv6, así que es posible que YouTube no cargue con el filtro activado. Cambia a una red con IPv4. | 106 / 97 / 117 |
| alert_ipv6_title | No IPv4 on this network | Không có IPv4 | Sin IPv4 en esta red | 23 / 13 / 20 |
| alert_lockdown_text | YTFocus cannot start, and Android blocks connections without VPN. Tap to open VPN settings and turn the block off. | YTFocus không bật được và Android chặn kết nối khi không có VPN. Chạm để mở cài đặt VPN và tắt mục chặn. | YTFocus no puede iniciarse y Android bloquea las conexiones sin VPN. Toca para abrir los ajustes de VPN y desactivar el bloqueo. | 114 / 104 / 128 |
| alert_lockdown_title | Network is blocked | Mạng bị chặn | La red está bloqueada | 18 / 12 / 21 |
| alert_noalarm_text | YTFocus could not set its restart timer, so it cannot bring the filter back by itself. Open the app and check that the filter is on. | YTFocus không đặt được hẹn giờ khởi động lại nên không tự bật lại bộ lọc được. Hãy mở ứng dụng để xem bộ lọc có đang bật không. | YTFocus no pudo programar su temporizador de reinicio, así que no puede reactivar el filtro por sí solo. Abre la aplicación y comprueba que el filtro esté activado. | 132 / 127 / 164 |
| alert_noalarm_title | Auto-restart is off | Không tự bật lại | Reinicio automático desactivado | 19 / 16 / 31 |
| alert_stopped_text | The VPN stopped, so YouTube is no longer filtered. Tap to turn it back on. | VPN đã dừng nên YouTube không còn được lọc. Chạm để bật lại. | La VPN se detuvo, así que YouTube ya no se filtra. Toca para volver a activarla. | 74 / 60 / 80 |
| alert_stopped_title | YTFocus filter stopped | Bộ lọc đã dừng | El filtro de YTFocus se detuvo | 22 / 14 / 30 |
| always_on_off | Off | Đang tắt | Desactivada | 3 / 8 / 11 |
| always_on_on | On | Đang bật | Activada | 2 / 8 / 8 |
| always_on_title | Always-on VPN | VPN luôn bật | VPN siempre activa | 13 / 12 / 18 |
| app_name | YTFocus | YTFocus | YTFocus | 7 / 7 / 7 |
| attn_battery | Battery limit may stop the filter. | Giới hạn pin có thể dừng bộ lọc. | El límite de batería puede detener el filtro. | 34 / 32 / 45 |
| attn_cert_expired | Certificate expired. Tap to fix. | Chứng chỉ đã hết hạn. Chạm để sửa. | El certificado caducó. Toca para solucionarlo. | 32 / 34 / 46 |
| attn_cert_expiring | Expires in %d days. | Hết hạn sau %d ngày. | Caduca en %d días. | 19 / 20 / 18 |
| attn_cert_missing | Missing. Tap to install. | Chưa có. Chạm để cài. | Falta. Toca para instalarlo. | 24 / 21 / 28 |
| attn_cert_untrusted | Not trusted by the browser. Tap to fix. | Trình duyệt chưa tin. Chạm để sửa. | El navegador no confía en él. Toca para solucionarlo. | 39 / 34 / 53 |
| attn_data_saver | Data Saver may block YTFocus. | Trình tiết kiệm dữ liệu có thể chặn YTFocus. | El Ahorro de datos puede bloquear YTFocus. | 29 / 44 / 42 |
| attn_filters_failed | Not updated. Tap to try again. | Chưa cập nhật. Chạm để thử lại. | No se actualizó. Toca para reintentar. | 30 / 31 / 38 |
| attn_lockdown | Network is blocked while the filter is off. | Mạng bị chặn khi bộ lọc tắt. | La red está bloqueada mientras el filtro está desactivado. | 43 / 28 / 58 |
| attn_no_pages | No page filtered yet. Tap to check. | Chưa lọc trang nào. Chạm để kiểm tra. | Aún no se filtró ninguna página. Toca para revisar. | 35 / 37 / 51 |
| attn_proxy | Wi-Fi proxy detected: YouTube not filtered | Phát hiện proxy Wi-Fi: YouTube không được lọc | Proxy de Wi-Fi detectado: YouTube sin filtrar | 42 / 45 / 45 |
| back_label | Back | Quay lại | Atrás | 4 / 8 / 5 |
| backup_export | Save settings to a file | Lưu cài đặt ra tệp | Guardar los ajustes en un archivo | 23 / 18 / 33 |
| backup_export_failed | Could not save the file | Không lưu được tệp | No se pudo guardar el archivo | 23 / 18 / 29 |
| backup_exported | Saved %1$s | Đã lưu %1$s | Guardado %1$s | 10 / 11 / 13 |
| backup_import | Load settings from a file | Nạp cài đặt từ tệp | Cargar los ajustes desde un archivo | 25 / 18 / 35 |
| backup_import_damaged | That backup is damaged | Tệp sao lưu bị hỏng | Esa copia está dañada | 22 / 19 / 21 |
| backup_import_failed | That file is not a YTFocus backup | Tệp không phải bản sao lưu YTFocus | Ese archivo no es una copia de YTFocus | 33 / 34 / 38 |
| backup_import_newer | That backup is from a newer YTFocus | Bản sao lưu của bản YTFocus mới hơn | Esa copia es de un YTFocus más nuevo | 35 / 35 / 36 |
| backup_import_too_large | That file is too large | Tệp quá lớn | Ese archivo es demasiado grande | 22 / 11 / 31 |
| backup_imported | Settings loaded | Đã nạp cài đặt | Ajustes cargados | 15 / 14 / 16 |
| backup_imported_missing | %1$d settings were not in the file, so they are back at their defaults. | %1$d cài đặt không có trong tệp nên đã về mặc định. | %1$d ajustes no estaban en el archivo, así que volvieron a los valores por defecto. | 71 / 51 / 83 |
| backup_imported_old | Settings loaded from version %1$d | Đã nạp cài đặt từ phiên bản %1$d | Ajustes cargados de la versión %1$d | 33 / 32 / 35 |
| backup_imported_topics_cut | Only %1$d of %2$d topics fit the app limit, the rest were dropped. | Chỉ %1$d trong %2$d chủ đề vừa giới hạn của ứng dụng, phần còn lại bị bỏ. | Solo %1$d de %2$d temas caben en el límite de la aplicación, el resto se descartó. | 66 / 73 / 82 |
| backup_reset | Reset all settings | Đặt lại toàn bộ cài đặt | Restablecer todos los ajustes | 18 / 23 / 29 |
| backup_reset_confirm | Confirm reset | Xác nhận đặt lại | Confirmar reinicio | 13 / 16 / 18 |
| backup_reset_done | Settings are back to defaults | Cài đặt đã về mặc định | Los ajustes volvieron a los valores por defecto | 29 / 22 / 47 |
| backup_reset_note | Everything goes back to defaults | Toàn bộ cài đặt về mặc định | Todo vuelve a los valores por defecto | 32 / 27 / 37 |
| bg_title | Background limits | Giới hạn chạy nền | Límites de fondo | 17 / 17 / 16 |
| blocks_group_app | App | Ứng dụng | Aplicación | 3 / 8 / 10 |
| blocks_group_comments | Comments and chat | Bình luận và trò chuyện | Comentarios y chat | 17 / 23 / 18 |
| blocks_group_feed | Home and search | Trang chủ và tìm kiếm | Inicio y búsqueda | 15 / 21 / 17 |
| blocks_group_promos | Merch and promos | Bán hàng và quảng bá | Productos y promociones | 16 / 20 / 23 |
| blocks_group_watch | Watch page | Trang xem | Página de reproducción | 10 / 9 / 22 |
| browser_get | Get Chrome | Tải Chrome | Instalar Chrome | 10 / 10 / 15 |
| browser_missing | No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start. | Chưa cài trình duyệt nào YTFocus lọc được, hoặc đã tắt hết. Bộ lọc chưa bật. | No está instalado Chrome (estable, Beta, Dev, Canary) ni Cromite. El filtro no se inició. | 99 / 76 / 89 |
| browsers_firefox_note | Firefox keeps its own certificate store, so it trusts the YTFocus certificate only after you set security.enterprise_roots.enabled to true in about:config (Firefox Beta or Firefox Nightly: the release build has no about:config). | Firefox giữ kho chứng chỉ riêng nên chỉ tin chứng chỉ YTFocus sau khi bật mục dùng chứng chỉ của hệ thống trong about:config (chỉ Firefox Beta và Nightly mở được about:config). | Firefox guarda sus propios certificados, así que solo confía en el certificado de YTFocus si pones security.enterprise_roots.enabled en true en about:config (Firefox Beta o Firefox Nightly: la versión estable no tiene about:config). | 228 / 176 / 232 |
| browsers_last_one | The filter needs one browser | Bộ lọc cần ít nhất một trình duyệt | El filtro necesita un navegador | 28 / 34 / 31 |
| browsers_none | No browser YTFocus can filter is installed. | Chưa cài trình duyệt nào YTFocus lọc được. | No hay instalado ningún navegador que YTFocus pueda filtrar. | 43 / 42 / 60 |
| browsers_section | Filtered browsers | Trình duyệt được lọc | Navegadores filtrados | 17 / 20 / 21 |
| browsers_title | Browsers | Trình duyệt | Navegadores | 8 / 11 / 11 |
| ca_failed | The certificate could not be read. The filter did not start. | Không đọc được chứng chỉ. Bộ lọc chưa bật. | No se pudo leer el certificado. El filtro no se inició. | 60 / 42 / 55 |
| ca_steps_honor | 1. Settings, Security, More settings\n2. Encryption and credentials, Install from storage\n3. CA certificate, then %1$s\nIf asked, set a screen lock first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Cài đặt, Bảo mật, Cài đặt khác\n2. Mã hóa và thông tin xác thực, Cài đặt từ bộ nhớ\n3. Chứng chỉ CA, rồi chọn %1$s\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 1. Ajustes, Seguridad, Más ajustes\n2. Cifrado y credenciales, Instalar desde el almacenamiento\n3. Certificado de CA y luego %1$s\nSi te lo pide, configura primero un bloqueo de pantalla. ¿No ves "Certificado de CA"? Elige el tipo CA o Autoridad de certificación. | 219 / 212 / 264 |
| cert_admin_hint | If "Install a certificate" is missing or grayed out, a work or school administrator may have blocked it. | Nếu thiếu hoặc không chạm được “Cài đặt chứng chỉ”, quản trị viên cơ quan hoặc trường học có thể đã chặn. | Si "Instalar un certificado" no aparece o está en gris, puede que un administrador del trabajo o del centro educativo lo haya bloqueado. | 104 / 105 / 136 |
| cert_body | Lets YTFocus filter youtube.com. Stays on your phone. | Để YTFocus lọc youtube.com. Chỉ lưu trên máy bạn. | Permite que YTFocus filtre youtube.com. Se queda en tu teléfono. | 53 / 49 / 64 |
| cert_cromite_hint | Cromite ignores user certificates unless its "allow-user-certificates" setting is on (chrome://flags, search "user certificate"). Turn it on and restart Cromite. Still failing? Turn off "Use secure DNS" in Privacy and security. | Cromite bỏ qua chứng chỉ người dùng nếu mục “allow-user-certificates” chưa bật (chrome://flags, tìm “user certificate”). Bật mục đó rồi khởi động lại Cromite. Vẫn lỗi? Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật. | Cromite ignora los certificados de usuario a menos que su ajuste "allow-user-certificates" esté activado (chrome://flags, busca "user certificate"). Actívalo y reinicia Cromite. ¿Sigue fallando? Desactiva "Usar DNS seguro" en Privacidad y seguridad. | 227 / 226 / 249 |
| cert_expires | Expires %1$s | Hết hạn %1$s | Caduca el %1$s | 12 / 12 / 14 |
| cert_expiry_unknown | Expiry unknown | Chưa rõ ngày hết hạn | Caducidad desconocida | 14 / 20 / 21 |
| cert_export_failed | Could not save the certificate file to Downloads. Try again. | Không lưu được tệp chứng chỉ vào Tải xuống. Thử lại. | No se pudo guardar el archivo del certificado en Descargas. Inténtalo de nuevo. | 60 / 52 / 79 |
| cert_install | Install certificate | Cài chứng chỉ | Instalar certificado | 19 / 13 / 20 |
| cert_install_failed | Could not open the certificate installer. In Settings, search for "Install a certificate". On Samsung, search for "Install from device storage". | Không mở được trình cài chứng chỉ. Trong Cài đặt, tìm “Cài đặt chứng chỉ”. Trên Samsung, tìm “Install from device storage”. | No se pudo abrir el instalador de certificados. En Ajustes, busca "Instalar un certificado". En Samsung, busca "Install from device storage". | 144 / 123 / 141 |
| cert_install_settings | Install certificate in settings | Cài chứng chỉ trong cài đặt | Instalar el certificado en Ajustes | 31 / 27 / 34 |
| cert_reinstall | Install again | Cài lại | Instalar de nuevo | 13 / 7 / 17 |
| cert_remove | To remove it: More security settings (Android 13 and newer), Encryption & credentials, User credentials, YTFocus CA, Remove. | Để gỡ: Chế độ cài đặt bảo mật khác (Android 13 trở lên), Mã hóa và thông tin xác thực, Thông tin xác thực người dùng, YTFocus CA, Gỡ. | Para quitarlo: Cifrado y credenciales, luego Credenciales de usuario, luego YTFocus CA y luego Quitar. | 124 / 133 / 102 |
| cert_state_attention | Needs attention | Cần chú ý | Requiere atención | 15 / 9 / 17 |
| cert_state_checking | Checking | Đang kiểm tra | Comprobando | 8 / 13 / 11 |
| cert_state_ok | Installed | Đã cài | Instalado | 9 / 6 / 9 |
| cert_title | Certificate | Chứng chỉ | Certificado | 11 / 9 / 11 |
| filter_state_save_failed | Could not save the filter state. It may not restart itself. | Không lưu được trạng thái bộ lọc. Có thể không tự bật lại. | Estado del filtro sin guardar. Puede que no se reinicie. | 59 / 58 / 56 |
| filters_reset_done | Filter list was reset | Đã đặt lại danh sách lọc | Se restableció la lista de filtros | 21 / 24 / 34 |
| filters_title | Filter list | Danh sách lọc | Lista de filtros | 11 / 13 / 16 |
| filters_updated | Filter list was updated | Đã cập nhật danh sách lọc | Se actualizó la lista de filtros | 23 / 25 / 32 |
| home_canary | YouTube may have changed its layout: no video cards found on several pages. Some may stay unfiltered. | YouTube có thể đã đổi giao diện: không thấy thẻ video trên nhiều trang. Một số video có thể chưa được lọc. | YouTube cambió su diseño: no se ven tarjetas de vídeo; algunas quedan sin filtrar. | 101 / 106 / 82 |
| home_cert_expired | Certificate expired. | Chứng chỉ đã hết hạn. | El certificado caducó. | 20 / 21 / 22 |
| home_cert_expiring | The certificate expires in %1$d days. Then a new one is made and you need to install it again. | Chứng chỉ hết hạn sau %1$d ngày. Khi đó YTFocus tạo chứng chỉ mới và bạn cần cài lại. | El certificado caduca en %1$d días. Después se crea uno nuevo y tendrás que instalarlo otra vez. | 94 / 85 / 96 |
| home_cert_missing | Certificate missing. YouTube will not load. Tap to install. | Thiếu chứng chỉ. YouTube sẽ không tải được. Chạm để cài. | Falta el certificado. YouTube no cargará. Toca para instalarlo. | 59 / 56 / 63 |
| home_cert_paused | Filter paused for YouTube: the browser does not trust the certificate. Tap to install again. | Bộ lọc tạm dừng cho YouTube: trình duyệt chưa tin chứng chỉ. Chạm để cài lại. | Filtro en pausa: el navegador no confía en el certificado. Toca para instalarlo otra vez. | 92 / 77 / 89 |
| home_hint_no_rules | No keywords yet. Add some to block videos. | Chưa có từ khóa nào. Thêm để chặn video. | Aún no hay palabras clave. Añade algunas para bloquear vídeos. | 42 / 40 / 62 |
| home_no_pages_warn | No YouTube page filtered yet. If pages look unfiltered, check the certificate is installed (Certificate page). | Chưa lọc trang YouTube nào. Nếu trang chưa được lọc, hãy kiểm tra xem chứng chỉ đã cài chưa (trang Chứng chỉ). | Aún no se filtró ninguna página de YouTube. Si no ves el filtro, revisa el certificado en la página Certificado. | 110 / 110 / 112 |
| home_notifications_off | Notifications are off. You won't know if the filter stops. | Thông báo đang tắt. Bạn sẽ không biết nếu bộ lọc dừng. | Las notificaciones están desactivadas. No sabrás si el filtro se detiene. | 58 / 54 / 73 |
| home_pages_filtered | Filtered %1$d pages since start. Last one %2$s. | Đã lọc %1$d trang từ lúc bật. Trang gần nhất: %2$s. | Se filtraron %1$d páginas desde el inicio. La última, %2$s. | 47 / 51 / 59 |
| home_private_dns_strict | Private DNS uses a hostname. YTFocus lets it through. If pages stop loading, set Private DNS to Automatic. | DNS riêng tư đang dùng tên máy chủ. YTFocus cho nó đi qua. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động. | El DNS privado usa un nombre de host; YTFocus lo deja pasar. Si algo no carga, ponlo en Automático. | 106 / 112 / 99 |
| keywords_help | One keyword per line. A plain word matches anywhere in a title or channel name. =word matches that exact word only. ^word matches titles or channel names that start with it. | Mỗi dòng một từ khóa. Từ thường khớp ở bất kỳ đâu trong tiêu đề hoặc tên kênh. =từ chỉ khớp đúng từ đó. ^từ khớp tiêu đề hoặc tên kênh bắt đầu bằng từ đó. | Una palabra clave por línea. Una palabra normal coincide en cualquier parte del título o del nombre del canal. =palabra solo coincide con esa palabra exacta. ^palabra coincide con títulos o nombres de canal que empiezan por ella. | 173 / 154 / 229 |
| keywords_hint | skibidi\n=game\n^review | skibidi\n=game\n^đánh giá | skibidi\n=game\n^reseña | 23 / 25 / 23 |
| keywords_save_failed | Could not save the keywords. | Không lưu được từ khóa. | Palabras clave sin guardar. | 28 / 23 / 27 |
| keywords_title | Block by keyword | Chặn theo từ khóa | Bloquear por palabra clave | 16 / 17 / 26 |
| kw_truncated | Only the first %1$d lines or 256 KiB are kept, %2$d characters each. The rest is cut when saved. | Chỉ giữ %1$d dòng đầu, tối đa 256 KiB, mỗi dòng %2$d ký tự. Phần còn lại bị cắt khi lưu. | Solo se guardan las primeras %1$d líneas o 256 KiB, de %2$d caracteres cada una. El resto se corta al guardar. | 96 / 88 / 110 |
| kw_warn_double_marker | Line %1$d: = and ^ cannot be combined. Use just one of them at the start of the line. | Dòng %1$d: không dùng chung = và ^. Chỉ đặt một trong hai ở đầu dòng. | Línea %1$d: no se pueden combinar = y ^. Usa solo uno de ellos al principio de la línea. | 85 / 69 / 88 |
| kw_warn_exclusion_only | Line %1$d: only an exclusion, no keyword before it. This line blocks nothing. Write the keyword first, e.g. remix !=word. | Dòng %1$d: chỉ có loại trừ, không có từ khóa phía trước. Dòng này không chặn được gì. Hãy viết từ khóa trước, ví dụ remix !=từ. | Línea %1$d: solo hay una exclusión, sin palabra clave delante. Esta línea no bloquea nada. Escribe primero la palabra clave, por ejemplo remix !=palabra. | 121 / 127 / 153 |
| kw_warn_glued_bang | Line %1$d: put a space before "!" to make an exclusion, e.g. remix !=word. As typed, "!" is plain text. | Dòng %1$d: cần dấu cách trước “!” để tạo loại trừ, ví dụ remix !=từ. Viết liền thì “!” chỉ là ký tự bình thường. | Línea %1$d: pon un espacio antes de "!" para crear una exclusión, por ejemplo remix !=palabra. Tal como está escrito, "!" es texto normal. | 103 / 112 / 138 |
| kw_warn_no_effect | Line %1$d: this line blocks nothing. "!" is an exclusion only when a letter or a digit follows it and a keyword comes before it; otherwise the line is just a phrase that matches nothing. | Dòng %1$d: dòng này không chặn được gì. “!” chỉ là loại trừ khi sau nó có chữ hoặc số và trước nó có từ khóa; nếu không, cả dòng chỉ còn một cụm từ không khớp gì. | Línea %1$d: esta línea no bloquea nada. "!" solo es una exclusión si le sigue una letra o un número y hay una palabra clave delante; si no, la línea es solo una frase que no coincide con nada. | 186 / 162 / 192 |
| language | Language | Ngôn ngữ | Idioma | 8 / 8 / 6 |
| language_en | English | English | English | 7 / 7 / 7 |
| language_es | Español | Español | Español | 7 / 7 / 7 |
| language_vi | Tiếng Việt | Tiếng Việt | Tiếng Việt | 10 / 10 / 10 |
| minutes_ago | %d minutes ago | %d phút trước | hace %d minutos | 14 / 13 / 15 |
| notif_channel_alerts | YTFocus alerts | Cảnh báo YTFocus | Alertas de YTFocus | 14 / 16 / 18 |
| notif_channel_alerts_desc | Tells you when the filter has stopped or cannot start. | Báo khi bộ lọc đã dừng hoặc không bật được. | Te avisa cuando el filtro se ha detenido o no puede iniciarse. | 54 / 43 / 62 |
| notif_channel_info | YTFocus notices | Thông báo YTFocus | Avisos de YTFocus | 15 / 17 / 17 |
| notif_channel_info_desc | Reminders such as turning YTFocus back on, auto-restart being off, or a network without IPv4. | Nhắc việc như bật lại YTFocus, tự bật lại đang tắt hay mạng không có IPv4. | Recordatorios como volver a activar YTFocus, que el reinicio automático esté desactivado o que la red no tenga IPv4. | 93 / 74 / 116 |
| notif_channel_running | YTFocus running | YTFocus đang chạy | YTFocus en marcha | 15 / 17 / 17 |
| notif_channel_running_desc | Shown while the filter is on, with a Stop button. | Hiện khi bộ lọc đang bật, có nút Dừng. | Se muestra mientras el filtro está activado, con un botón Detener. | 49 / 38 / 66 |
| notif_title | YTFocus is filtering YouTube | YTFocus đang lọc YouTube | YTFocus está filtrando YouTube | 28 / 24 / 30 |
| preset_code | Programming | Lập trình | Programación | 11 / 9 / 12 |
| preset_drama | Drama and clickbait | Drama và câu view | Drama y cebo de clics | 19 / 17 / 21 |
| preset_games | Games | Game | Juegos | 5 / 4 / 6 |
| preset_only_show | Only show: %1$s | Chỉ hiện: %1$s | Solo mostrar: %1$s | 15 / 14 / 18 |
| preset_state_add | Add | Thêm | Añadir | 3 / 4 / 6 |
| preset_state_added | Added | Đã thêm | Añadido | 5 / 7 / 7 |
| preset_study | Study | Học tập | Estudio | 5 / 7 / 7 |
| reset_filters | Reset filter list | Đặt lại danh sách lọc | Restablecer la lista de filtros | 17 / 21 / 31 |
| retry_action | Try again | Thử lại | Reintentar | 9 / 7 / 10 |
| section_blocks | Hide page elements | Ẩn thành phần trang | Ocultar elementos | 18 / 19 / 17 |
| setup_allow | Allow | Cho phép | Permitir | 5 / 8 / 8 |
| setup_allow_unrestricted | Open battery settings | Mở cài đặt pin | Abrir los ajustes de batería | 21 / 14 / 28 |
| setup_b1 | So you know if the filter stops. | Để bạn biết khi bộ lọc dừng. | Para que sepas si el filtro se detiene. | 32 / 28 / 39 |
| setup_b2 | Lets YTFocus filter youtube.com only. | Để YTFocus chỉ lọc youtube.com. | Permite que YTFocus filtre solo youtube.com. | 37 / 31 / 44 |
| setup_b3 | Android asks once. Tap OK. | Android hỏi một lần. Chạm OK. | Android lo pregunta una vez. Toca Aceptar. | 26 / 29 / 42 |
| setup_b4 | Set YTFocus to Unrestricted so Android does not stop it. | Đặt YTFocus là Không hạn chế để Android không tự tắt. | Pon YTFocus en Sin restricciones para que Android no la detenga. | 56 / 53 / 64 |
| setup_b5 | Open YouTube in a browser you turned on. | Mở YouTube trong một trình duyệt đã bật. | Abre YouTube en Chrome o Cromite. | 40 / 40 / 33 |
| setup_browser_restart_note | Then close and reopen the browser once, or its first page is not filtered. | Sau đó đóng và mở lại trình duyệt một lần, nếu không trang đầu tiên sẽ không được lọc. | Luego cierra y vuelve a abrir el navegador una vez, o su primera página no se filtrará. | 74 / 86 / 87 |
| setup_cert | Certificate | Chứng chỉ | Certificado | 11 / 9 / 11 |
| setup_cert_steps | 1. Encryption & credentials\n2. Install a certificate, CA certificate\n3. Install anyway, %1$s (in Downloads)\nAsked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Mã hóa và thông tin xác thực\n2. Cài đặt chứng chỉ, Chứng chỉ CA\n3. Vẫn cài đặt, %1$s (trong Tải xuống)\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 1. Cifrado y credenciales\n2. Instalar un certificado, Certificado de CA\n3. Instalar de todos modos, %1$s (en Descargas)\n¿Te pide un bloqueo de pantalla? Configúralo primero. ¿No ves "Certificado de CA"? Elige el tipo CA o Autoridad de certificación. | 214 / 202 / 252 |
| setup_cert_steps_14 | 1. More security settings\n2. Encryption & credentials, Install a certificate\n3. CA certificate, Install anyway\n4. %1$s (in Downloads)\nAsked for a screen lock? Set one first. No "CA certificate"? Pick the CA or Certificate authority type. | 1. Chế độ cài đặt bảo mật khác\n2. Mã hóa và thông tin xác thực, Cài đặt chứng chỉ\n3. Chứng chỉ CA, Vẫn cài đặt\n4. %1$s (trong Tải xuống)\nNếu được hỏi, hãy đặt khóa màn hình trước. Không thấy “Chứng chỉ CA”? Chọn loại chứng chỉ CA. | 1. Ajustes, Seguridad y privacidad\n2. Más seguridad y privacidad (o Más ajustes de seguridad), Cifrado y credenciales, Instalar un certificado\n3. Certificado de CA, Instalar de todos modos\n4. %1$s (en Descargas)\n¿Te pide un bloqueo de pantalla? Configúralo primero. ¿No ves "Certificado de CA"? Elige el tipo CA o Autoridad de certificación. | 241 / 234 / 345 |
| setup_finish | Done | Xong | Listo | 4 / 4 / 5 |
| setup_open_settings | Open settings | Mở cài đặt | Abrir Ajustes | 13 / 10 / 13 |
| setup_skip | Not now | Để sau | Ahora no | 7 / 6 / 8 |
| setup_skip_battery_note | Skipping this: Android may pause the filter when the screen is off. | Bỏ qua bước này: Android có thể tạm dừng bộ lọc khi màn hình tắt. | Si lo omites: Android puede pausar el filtro cuando la pantalla esté apagada. | 67 / 65 / 77 |
| setup_skip_cert | Skip for now (YouTube won't be filtered) | Bỏ qua (YouTube sẽ không được lọc) | Saltar por ahora (YouTube no se filtrará) | 40 / 34 / 41 |
| setup_skip_cert_note | You can install the certificate later in Settings. | Có thể cài chứng chỉ sau trong Cài đặt. | Puedes instalar el certificado más tarde en Ajustes. | 50 / 39 / 52 |
| setup_start | Turn on | Bật | Activar | 7 / 3 / 7 |
| setup_step_of | Step %1$d of %2$d | Bước %1$d trong %2$d | Paso %1$d de %2$d | 17 / 20 / 17 |
| setup_t1 | Allow notifications | Cho phép thông báo | Permitir notificaciones | 19 / 18 / 23 |
| setup_t2 | Install the certificate | Cài chứng chỉ | Instala el certificado | 23 / 13 / 22 |
| setup_t3 | Turn on the filter | Bật bộ lọc | Activa el filtro | 18 / 10 / 16 |
| setup_t4 | Keep it running | Giữ ứng dụng chạy nền | Mantén la aplicación en marcha | 15 / 21 / 30 |
| setup_t5 | All set | Xong rồi | Todo listo | 7 / 8 / 10 |
| setup_vpn_settings | Open VPN settings | Mở cài đặt VPN | Abrir los ajustes de VPN | 17 / 14 / 24 |
| start_filter | Turn filter on | Bật bộ lọc | Activar el filtro | 14 / 10 / 17 |
| status_doh_blocked | Secure DNS blocked: %1$d | DNS bảo mật bị chặn: %1$d | DNS seguro bloqueado: %1$d | 24 / 25 / 26 |
| status_doh_hint | If "Use secure DNS" in the browser has a custom provider, turn it off or choose "Automatic". | Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”. | Si "Usar DNS seguro" en el navegador tiene un proveedor personalizado, desactívalo o elige "Automático". | 92 / 102 / 104 |
| status_ech | %d connections used ECH and were not filtered. | %d kết nối dùng ECH nên không được lọc. | %d conexiones usaron ECH y no se filtraron. | 46 / 39 / 43 |
| status_json_skipped | Filtering skipped: %1$d responses | Phản hồi chưa được lọc: %1$d | Filtrado omitido: %1$d respuestas | 33 / 28 / 33 |
| status_n_more | %d more | thêm %d | %d más | 7 / 7 / 6 |
| status_none | Nothing to report. | Không có gì cần báo. | Nada que informar. | 18 / 20 / 18 |
| status_page_skipped | Pages shown without filtering: %1$d | Trang hiển thị chưa được lọc: %1$d | Páginas mostradas sin filtrar: %1$d | 35 / 34 / 35 |
| status_selectors_stale | %1$d selector no longer matches | %1$d selector không còn khớp | %1$d selectores ya no coinciden | 31 / 28 / 31 |
| status_title | Status | Trạng thái | Estado | 6 / 10 / 6 |
| stop_filter | Turn filter off | Tắt bộ lọc | Desactivar el filtro | 15 / 10 / 20 |
| stop_in_vpn_settings | Turn off in VPN settings | Tắt trong cài đặt VPN | Desactivar en los ajustes de VPN | 24 / 21 / 32 |
| stop_vpn | Stop | Dừng | Detener | 4 / 4 / 7 |
| t_disableAnnotations | Disable annotations | Tắt chú thích | Desactivar las anotaciones | 19 / 13 / 26 |
| t_disableAutoplay | Disable autoplay | Tắt tự động phát | Desactivar auto-reproducción | 16 / 16 / 28 |
| t_filterComments | Filter keywords in comments | Lọc từ khóa trong bình luận | Filtrar palabras clave en los comentarios | 27 / 27 / 41 |
| t_hideActionBar | Hide like and share buttons | Ẩn nút thích và chia sẻ | Ocultar los botones Me gusta y Compartir | 27 / 23 / 40 |
| t_hideChannelBar | Hide channel and Subscribe | Ẩn tên kênh và nút Đăng ký | Ocultar el canal y Suscribirse | 26 / 26 / 30 |
| t_hideChat | Hide live chat | Ẩn chat trực tiếp | Ocultar el chat en directo | 14 / 17 / 26 |
| t_hideCommentAvatars | Hide comment profile photos | Ẩn ảnh đại diện bình luận | Ocultar las fotos de perfil de los comentarios | 27 / 25 / 46 |
| t_hideComments | Hide comments | Ẩn bình luận | Ocultar los comentarios | 13 / 12 / 23 |
| t_hideDescription | Hide video description | Ẩn mô tả video | Ocultar la descripción del vídeo | 22 / 14 / 32 |
| t_hideEndcards | Hide end cards | Ẩn thẻ cuối video | Ocultar las tarjetas finales | 14 / 17 / 28 |
| t_hideEndscreen | Hide end screen | Ẩn màn hình kết thúc | Ocultar la pantalla final | 15 / 20 / 25 |
| t_hideExplore | Hide Explore and Trending | Ẩn Khám phá và Thịnh hành | Ocultar Explorar y Tendencias | 25 / 25 / 29 |
| t_hideFundraiser | Hide fundraisers | Ẩn mục gây quỹ | Ocultar las colectas | 16 / 14 / 20 |
| t_hideHeader | Hide top bar | Ẩn thanh trên cùng | Ocultar la barra superior | 12 / 18 / 25 |
| t_hideHome | Hide home feed | Ẩn đề xuất Trang chủ | Ocultar el inicio | 14 / 20 / 17 |
| t_hideInapt | Hide unrelated results | Ẩn kết quả không liên quan | Ocultar los resultados no relacionados | 22 / 26 / 38 |
| t_hideInaptShelves | Hide search shelves | Ẩn mục gợi ý khi tìm | Ocultar los estantes de búsqueda | 19 / 20 / 32 |
| t_hideMerch | Hide merch, tickets, offers | Ẩn hàng hóa, vé, ưu đãi | Ocultar productos, entradas y ofertas | 27 / 23 / 37 |
| t_hideMixes | Hide Mixes | Ẩn Mix | Ocultar las listas Mix | 10 / 6 / 22 |
| t_hideMoreFromYouTube | Hide More from YouTube | Ẩn mục “Thêm từ YouTube” | Ocultar Más de YouTube | 22 / 24 / 22 |
| t_hideNotifications | Hide notifications | Ẩn thông báo | Ocultar las notificaciones | 18 / 12 / 26 |
| t_hidePlaylist | Hide playlists | Ẩn danh sách phát | Ocultar listas de vídeos | 14 / 17 / 24 |
| t_hideRecommended | Hide recommended videos | Ẩn video gợi ý | Ocultar los vídeos recomendados | 23 / 14 / 31 |
| t_hideShorts | Hide Shorts | Ẩn Shorts | Ocultar Shorts | 11 / 9 / 14 |
| t_hideSidebar | Hide video sidebar | Ẩn thanh bên video | Ocultar la barra lateral del vídeo | 18 / 18 / 34 |
| t_hideSubscriptions | Hide Subscriptions page | Ẩn trang Kênh đăng ký | Ocultar la página Suscripciones | 23 / 21 / 31 |
| t_hideVideoInfo | Hide video info | Ẩn thông tin video | Ocultar información del vídeo | 15 / 18 / 29 |
| t_ignored_reason | Ignored: Open Subscriptions as Home is on | Bỏ qua vì “Mở Kênh đăng ký làm Trang chủ” đang bật | Ignorado: Suscripciones como inicio activado | 41 / 50 / 44 |
| t_redirectHomeToSubs | Open Subscriptions as Home | Mở Kênh đăng ký làm Trang chủ | Abrir Suscripciones como inicio | 26 / 29 / 31 |
| t_redirectNote | Hide Subscriptions page is off while this is on. | Ẩn trang Kênh đăng ký bị tắt khi mục này bật. | Ocultar la página Suscripciones está desactivado mientras esto esté activado. | 48 / 45 / 77 |
| t_showOnChannels | Show-only on channel pages | Chỉ hiện trên trang kênh | Mostrar solo en las páginas de canal | 26 / 24 / 36 |
| t_whitelistOn | Only these channels | Chỉ các kênh này | Solo estos canales | 19 / 16 / 18 |
| toggle_save_failed | Could not save this setting. | Không lưu được cài đặt này. | No se guardó este ajuste. | 28 / 27 / 25 |
| topic_channels | Channels | Kênh | Canales | 8 / 4 / 7 |
| topic_counts | %1$s, %2$s | %1$s, %2$s | %1$s, %2$s | 10 / 10 / 10 |
| topic_delete | Delete topic | Xóa chủ đề | Eliminar tema | 12 / 10 / 13 |
| topic_deleted | Deleted %1$s | Đã xóa %1$s | Se eliminó %1$s | 12 / 11 / 15 |
| topic_edit_title | Topic | Chủ đề | Tema | 5 / 6 / 4 |
| topic_empty | Empty | Trống | Vacío | 5 / 5 / 5 |
| topic_hint | Show only keeps videos matching any topic. | Chỉ hiện giữ lại video khớp với bất kỳ chủ đề nào. | Solo mostrar conserva los vídeos que coincidan con algún tema. | 42 / 50 / 62 |
| topic_keywords | Keywords | Từ khóa | Palabras clave | 8 / 7 / 14 |
| topic_mode_hide | Hide | Ẩn | Ocultar | 4 / 2 / 7 |
| topic_mode_show | Show only | Chỉ hiện | Solo mostrar | 9 / 8 / 12 |
| topic_n_channels | %d channels | %d kênh | %d canales | 11 / 7 / 10 |
| topic_n_keywords | %d keywords | %d từ khóa | %d palabras clave | 11 / 10 / 17 |
| topic_name | Name | Tên | Nombre | 4 / 3 / 6 |
| topic_new_name | New topic | Chủ đề mới | Tema nuevo | 9 / 10 / 10 |
| topic_off | Off | Tắt | Desactivado | 3 / 3 / 11 |
| topic_on | On | Bật | Activado | 2 / 3 / 8 |
| topic_on_disabled | Empty, add a keyword to turn on | Trống, thêm từ khóa để bật | Vacío, añade una palabra clave para activarlo | 31 / 26 / 45 |
| topic_on_named | Turn on topic %1$s | Bật chủ đề %1$s | Activar el tema %1$s | 18 / 15 / 20 |
| topic_save_failed | Could not save your changes to this topic. | Không lưu được thay đổi của chủ đề này. | No se guardaron los cambios del tema. | 42 / 39 / 37 |
| topic_syntax_hint | Prefix = for a whole word, ^ for starts with. Add a space then !word to skip titles containing that text, or a space then !=word to skip only the whole word, e.g. =game !nba. Case is ignored; an accented keyword matches its own accents only (má does not match ma), the two spellings of one word with the tone on either vowel still match (hoà = hòa), and a keyword without accents matches every accent variant, so !mua also skips "mưa". Hidden zero-width characters are removed from titles, so a phrase with a space will not match a title where that space is a zero-width character. | Đặt = trước để khớp nguyên từ, ^ để khớp đầu tiêu đề hoặc tên kênh. Thêm một dấu cách rồi !từ để bỏ qua tiêu đề chứa đoạn chữ đó, hoặc dấu cách rồi !=từ để chỉ bỏ qua khi là nguyên từ, ví dụ =game !nba. Không phân biệt hoa thường; từ khóa có dấu chỉ khớp đúng dấu của nó (má không khớp ma), còn hai cách đặt dấu thanh trên nguyên âm đôi vẫn khớp nhau (hoà = hòa), và từ khóa không dấu khớp mọi biến thể dấu (`!mua` bỏ qua cả “mưa”). Ký tự ẩn có độ rộng bằng 0 bị xóa khỏi tiêu đề, nên cụm có dấu cách sẽ không khớp nếu tiêu đề dùng ký tự ẩn thay dấu cách. | Pon = delante para una palabra completa y ^ para empezar por. Añade un espacio y luego !palabra para saltar los títulos que contengan ese texto, o un espacio y luego !=palabra para saltar solo la palabra completa, por ejemplo =game !nba. La coincidencia ignora mayúsculas y acentos, así que !mua también salta "mưa". Los caracteres invisibles de ancho cero se quitan de los títulos, así que una frase con un espacio no coincidirá con un título donde ese espacio sea un carácter de ancho cero. | 581 / 555 / 492 |
| topic_syntax_title | Keyword syntax | Cú pháp từ khóa | Sintaxis de palabras clave | 14 / 15 / 26 |
| topic_undo | Undo | Hoàn tác | Deshacer | 4 / 8 / 8 |
| topics_add | Add topic | Thêm chủ đề | Añadir tema | 9 / 11 / 11 |
| topics_add_failed | Could not save the topic. | Không lưu được chủ đề. | No se pudo guardar el tema. | 25 / 22 / 27 |
| topics_full | You already have the maximum of %1$d topics. | Bạn đã có tối đa %1$d chủ đề. | Ya tienes el máximo de %1$d temas. | 44 / 29 / 34 |
| topics_only | Only: %1$d | Chỉ %1$d | Solo: %1$d | 10 / 8 / 10 |
| topics_presets | Presets | Mẫu có sẵn | Ajustes predefinidos | 7 / 10 / 20 |
| topics_title | Topics | Chủ đề | Temas | 6 / 6 / 5 |
| vpn_cert_needed | Filter needs the certificate | Bộ lọc cần chứng chỉ | El filtro necesita el certificado | 28 / 20 / 33 |
| vpn_denied | VPN permission denied | Quyền VPN bị từ chối | Permiso de VPN denegado | 21 / 20 / 23 |
| vpn_failed | Could not start the VPN on this device | Không khởi động được VPN trên máy này | No se pudo iniciar la VPN en este dispositivo | 38 / 37 / 45 |
| vpn_on_idle | On, nothing filtered yet | Đang bật, chưa lọc gì | Activado, aún sin filtrar | 24 / 21 / 25 |
| vpn_running | Filter is on | Bộ lọc đang bật | El filtro está activado | 12 / 15 / 23 |
| vpn_stopped | Filter is off | Bộ lọc đang tắt | El filtro está desactivado | 13 / 15 / 26 |
| vpn_try_again | Try again | Thử lại | Reintentar | 9 / 7 / 10 |
| whitelist_count | %1$d channels | %1$d kênh | %1$d canales | 13 / 9 / 12 |
| whitelist_hint | Channel names, one per line | Tên kênh, mỗi dòng một tên | Nombres de canales, uno por línea | 27 / 26 / 33 |
| whitelist_note | One channel name per line. A card whose channel cannot be read is left alone. | Mỗi dòng một tên kênh. Thẻ không đọc được tên kênh thì để nguyên. | Un nombre de canal por línea. La tarjeta cuyo canal no se puede leer se deja como está. | 77 / 65 / 87 |
| whitelist_on_note | Videos from other channels are hidden | Video từ kênh khác bị ẩn | Los vídeos de otros canales se ocultan | 37 / 24 / 38 |
| whitelist_save_failed | Could not save the channel list. | Không lưu được danh sách kênh. | No se guardó la lista de canales. | 32 / 30 / 33 |
| whitelist_title | Only these channels | Chỉ các kênh này | Solo estos canales | 19 / 16 / 18 |
