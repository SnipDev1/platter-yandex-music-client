Summary: APPLICATION_SUMMARY
Name: APPLICATION_PACKAGE
Version: APPLICATION_VERSION
Release: APPLICATION_RELEASE
License: APPLICATION_LICENSE_TYPE
Vendor: APPLICATION_VENDOR

%if "xAPPLICATION_URL" != "x"
URL: APPLICATION_URL
%endif

Provides: APPLICATION_PACKAGE

%if "xAPPLICATION_GROUP" != "x"
Group: APPLICATION_GROUP
%endif

Autoprov: 0
Autoreq: 0
%if "xPACKAGE_DEFAULT_DEPENDENCIES" != "x" || "xPACKAGE_CUSTOM_DEPENDENCIES" != "x"
Requires: PACKAGE_DEFAULT_DEPENDENCIES PACKAGE_CUSTOM_DEPENDENCIES
%endif

%define __jar_repack %{nil}
%define _build_id_links none

%define package_filelist %{_builddir}/%{name}.files
%define app_filelist %{_builddir}/%{name}.app.files
%define filesystem_filelist %{_builddir}/%{name}.filesystem.files
%define default_filesystem / /opt /usr /usr/bin /usr/lib /usr/local /usr/local/bin /usr/local/lib

%description
APPLICATION_DESCRIPTION

%global __os_install_post %{nil}

%prep

%build

%install
rm -rf %{buildroot}
install -d -m 755 %{buildroot}APPLICATION_DIRECTORY
cp -r %{_sourcedir}APPLICATION_DIRECTORY/* %{buildroot}APPLICATION_DIRECTORY
%if "xAPPLICATION_LICENSE_FILE" != "x"
  %define license_install_file %{_defaultlicensedir}/%{name}-%{version}/%{basename:APPLICATION_LICENSE_FILE}
  install -d -m 755 "%{buildroot}%{dirname:%{license_install_file}}"
  install -m 644 "APPLICATION_LICENSE_FILE" "%{buildroot}%{license_install_file}"
%endif

install -d -m 755 "%{buildroot}/usr/share/applications"
install -d -m 755 "%{buildroot}/usr/share/icons/hicolor/256x256/apps"
install -d -m 755 "%{buildroot}/usr/bin"
install -d -m 755 "%{buildroot}/etc/yum.repos.d"
cat > "%{buildroot}/etc/yum.repos.d/platter.repo" <<'EOF'
[platter]
name=Platter Repository
baseurl=https://raw.githubusercontent.com/SnipDev1/platter-yandex-music-client/dnf-repo/
enabled=1
gpgcheck=0
repo_gpgcheck=0
EOF
chmod 644 "%{buildroot}/etc/yum.repos.d/platter.repo"
cat > "%{buildroot}/usr/share/applications/APPLICATION_PACKAGE.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Platter
Comment=Platter - vinyl turntable client for Yandex Music
Exec=APPLICATION_DIRECTORY/bin/Platter %U
Icon=APPLICATION_PACKAGE
Terminal=false
Categories=AudioVideo;Audio;Player;
MimeType=x-scheme-handler/platter;
StartupWMClass=com-platter-music-desktop-MainKt
EOF
chmod 644 "%{buildroot}/usr/share/applications/APPLICATION_PACKAGE.desktop"
install -m 644 "%{buildroot}APPLICATION_DIRECTORY/lib/Platter.png" "%{buildroot}/usr/share/icons/hicolor/256x256/apps/APPLICATION_PACKAGE.png"
ln -sf "APPLICATION_DIRECTORY/bin/Platter" "%{buildroot}/usr/bin/APPLICATION_PACKAGE"

(cd %{buildroot} && find ".APPLICATION_DIRECTORY" -type d) | sed -e 's/^\.//' -e '/^$/d' | sort > %{app_filelist}
{ rpm -ql filesystem 2>/dev/null || echo %{default_filesystem} | tr ' ' '\n'; } | sort -u > %{filesystem_filelist}
comm -23 %{app_filelist} %{filesystem_filelist} > %{package_filelist}
sed -i -e 's/.*/%dir "&"/' %{package_filelist}
(cd %{buildroot} && find . -not -type d) | sed -e 's/^\.//' -e 's/.*/"&"/' >> %{package_filelist}
%if "xAPPLICATION_LICENSE_FILE" != "x"
  sed -i -e 's|"%{license_install_file}"||' -e '/^$/d' %{package_filelist}
%endif

%files -f %{package_filelist}
%if "xAPPLICATION_LICENSE_FILE" != "x"
  %license "%{license_install_file}"
%endif

%post
rm -f /usr/local/share/applications/APPLICATION_PACKAGE-Platter.desktop \
      /usr/share/applications/APPLICATION_PACKAGE-Platter.desktop 2>/dev/null || true
update-desktop-database -q /usr/share/applications >/dev/null 2>&1 || true
touch -c /usr/share/icons/hicolor >/dev/null 2>&1 || true
gtk-update-icon-cache -q -t -f /usr/share/icons/hicolor >/dev/null 2>&1 || true

%postun
if [ "$1" -eq 0 ]; then
    update-desktop-database -q /usr/share/applications >/dev/null 2>&1 || true
    touch -c /usr/share/icons/hicolor >/dev/null 2>&1 || true
    gtk-update-icon-cache -q -t -f /usr/share/icons/hicolor >/dev/null 2>&1 || true
fi

%clean
