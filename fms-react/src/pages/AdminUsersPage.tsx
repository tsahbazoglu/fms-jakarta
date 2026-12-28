import React, { useEffect, useRef, useState } from 'react';
import { Card } from 'primereact/card';
import { InputText } from 'primereact/inputtext';
import { Button } from 'primereact/button';
import { Chip } from 'primereact/chip';
import { Dropdown } from 'primereact/dropdown';
import { MultiSelect } from 'primereact/multiselect';
import { Dialog } from 'primereact/dialog';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { LdapUserCreatePayload, LdapUserDto } from '../api/types';

export const AdminUsersPage: React.FC = () => {
  const toast = useRef<Toast>(null);

  const [allRoles, setAllRoles] = useState<string[]>([]);
  const [searchUid, setSearchUid] = useState('');
  const [selectedUser, setSelectedUser] = useState<LdapUserDto | null>(null);
  const [roleToAdd, setRoleToAdd] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const [createVisible, setCreateVisible] = useState(false);
  const [newUser, setNewUser] = useState<LdapUserCreatePayload>({
    uid: '',
    firstName: '',
    lastName: '',
    email: '',
    password: '',
    roles: [],
  });

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  useEffect(() => {
    void fmsApi
      .listAdminRoles()
      .then((res) => setAllRoles(res.roles || []))
      .catch((err) => showError(err, 'Roller yüklenirken bir hata oluştu.'));
  }, []);

  const handleLookup = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!searchUid.trim()) return;
    setLoading(true);
    try {
      const user = await fmsApi.getAdminUser(searchUid.trim());
      setSelectedUser(user);
    } catch (err) {
      setSelectedUser(null);
      showError(err, 'Kullanıcı sorgulanırken bir hata oluştu.');
    } finally {
      setLoading(false);
    }
  };

  const handleAddRole = async () => {
    if (!selectedUser || !roleToAdd) return;
    try {
      const res = await fmsApi.addAdminUserRoles(selectedUser.uid, [roleToAdd]);
      setSelectedUser({ ...selectedUser, roles: res.roles });
      setRoleToAdd(null);
      toast.current?.show({ severity: 'success', summary: 'Rol Eklendi', detail: `${roleToAdd} atandı.`, life: 3000 });
    } catch (err) {
      showError(err, 'Rol atama işlemi sırasında bir hata oluştu.');
    }
  };

  const handleRemoveRole = async (role: string) => {
    if (!selectedUser) return;
    try {
      const res = await fmsApi.removeAdminUserRole(selectedUser.uid, role);
      setSelectedUser({ ...selectedUser, roles: res.roles });
      toast.current?.show({ severity: 'info', summary: 'Rol Kaldırıldı', detail: `${role} kaldırıldı.`, life: 3000 });
    } catch (err) {
      showError(err, 'Rol kaldırma işlemi sırasında bir hata oluştu.');
    }
  };

  const handleResetPassword = async () => {
    if (!selectedUser) return;
    try {
      await fmsApi.resetAdminUserPassword(selectedUser.uid);
      toast.current?.show({
        severity: 'success',
        summary: 'Şifre Sıfırlandı',
        detail: `${selectedUser.uid} kullanıcısı için yeni şifre oluşturuldu.`,
        life: 3500,
      });
    } catch (err) {
      showError(err, 'Şifre sıfırlama işlemi sırasında bir hata oluştu.');
    }
  };

  const handleCreateUser = async () => {
    try {
      const created = await fmsApi.createAdminUser(newUser);
      setSelectedUser(created);
      setCreateVisible(false);
      setNewUser({ uid: '', firstName: '', lastName: '', email: '', password: '', roles: [] });
      toast.current?.show({
        severity: 'success',
        summary: 'Kullanıcı Oluşturuldu',
        detail: `${created.uid} başarıyla oluşturuldu.`,
        life: 3500,
      });
    } catch (err) {
      showError(err, 'Kullanıcı oluşturulurken bir hata oluştu.');
    }
  };

  return (
    <div className="flex flex-column gap-4">
      <Toast ref={toast} />

      <Card
        title="LDAP Kullanıcı Yönetimi"
        subTitle="Yönetici yetkisi gerektirir (/api/v1/admin/users)"
      >
        <div className="flex flex-wrap gap-2 justify-content-between align-items-center mb-4">
          <form onSubmit={handleLookup} className="flex gap-2">
            <InputText
              value={searchUid}
              onChange={(e) => setSearchUid(e.target.value)}
              placeholder="Kullanıcı adı (uid) ara..."
            />
            <Button type="submit" label="Sorgula" icon="pi pi-search" loading={loading} />
          </form>

          <Button
            label="Yeni Kullanıcı"
            icon="pi pi-user-plus"
            onClick={() => setCreateVisible(true)}
          />
        </div>

        {selectedUser && (
          <div className="surface-section border-1 surface-border border-round p-3 flex flex-column gap-3">
            <div className="flex justify-content-between align-items-center">
              <div>
                <h3 className="m-0">{selectedUser.uid}</h3>
                <span className="text-600">{selectedUser.email || 'E-posta yok'}</span>
              </div>
              <Button
                label="Şifre Sıfırla"
                icon="pi pi-key"
                severity="warning"
                outlined
                size="small"
                onClick={() => void handleResetPassword()}
              />
            </div>

            <div>
              <p className="font-medium mt-0 mb-2">Atanmış Roller</p>
              <div className="flex flex-wrap gap-2 mb-3">
                {selectedUser.roles.map((role) => (
                  <Chip
                    key={role}
                    label={role}
                    removable
                    onRemove={() => {
                      void handleRemoveRole(role);
                      return true;
                    }}
                  />
                ))}
                {selectedUser.roles.length === 0 && (
                  <span className="text-500">Atanmış rol yok.</span>
                )}
              </div>

              <div className="flex gap-2 align-items-center">
                <Dropdown
                  value={roleToAdd}
                  options={allRoles.filter((r) => !selectedUser.roles.includes(r))}
                  onChange={(e) => setRoleToAdd(e.value)}
                  placeholder="Rol seçin..."
                  filter
                />
                <Button
                  label="Rol Ekle"
                  icon="pi pi-plus"
                  size="small"
                  disabled={!roleToAdd}
                  onClick={() => void handleAddRole()}
                />
              </div>
            </div>
          </div>
        )}
      </Card>

      <Dialog
        header="Yeni LDAP Kullanıcısı"
        visible={createVisible}
        style={{ width: '32rem' }}
        onHide={() => setCreateVisible(false)}
        footer={
          <div className="flex justify-content-end gap-2">
            <Button
              label="İptal"
              severity="secondary"
              outlined
              onClick={() => setCreateVisible(false)}
            />
            <Button
              label="Oluştur"
              icon="pi pi-check"
              disabled={!newUser.uid.trim() || !newUser.email.trim()}
              onClick={() => void handleCreateUser()}
            />
          </div>
        }
      >
        <div className="flex flex-column gap-3 pt-2">
          <InputText
            placeholder="Kullanıcı Adı (uid) *"
            value={newUser.uid}
            onChange={(e) => setNewUser((u) => ({ ...u, uid: e.target.value }))}
          />
          <InputText
            placeholder="Ad"
            value={newUser.firstName || ''}
            onChange={(e) => setNewUser((u) => ({ ...u, firstName: e.target.value }))}
          />
          <InputText
            placeholder="Soyad"
            value={newUser.lastName || ''}
            onChange={(e) => setNewUser((u) => ({ ...u, lastName: e.target.value }))}
          />
          <InputText
            placeholder="E-posta *"
            value={newUser.email}
            onChange={(e) => setNewUser((u) => ({ ...u, email: e.target.value }))}
          />
          <InputText
            placeholder="Şifre (boş bırakılırsa otomatik üretilir)"
            type="password"
            value={newUser.password || ''}
            onChange={(e) => setNewUser((u) => ({ ...u, password: e.target.value }))}
          />
          <MultiSelect
            value={newUser.roles || []}
            options={allRoles}
            onChange={(e) => setNewUser((u) => ({ ...u, roles: e.value }))}
            placeholder="Roller seçin"
            display="chip"
            filter
          />
        </div>
      </Dialog>
    </div>
  );
};
